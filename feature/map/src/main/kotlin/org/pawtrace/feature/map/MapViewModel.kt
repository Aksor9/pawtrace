package org.pawtrace.feature.map

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.common.DispatcherProvider
import org.pawtrace.core.domain.device.HeadingSource
import org.pawtrace.core.domain.device.LocationAvailability
import org.pawtrace.core.domain.device.LocationUse
import org.pawtrace.core.domain.search.SearchAssistant
import org.pawtrace.core.domain.search.SearchRequest
import org.pawtrace.core.domain.tracking.UserLocator
import org.pawtrace.core.domain.tracking.UserWhereabouts
import org.pawtrace.core.geo.Geodesy
import org.pawtrace.core.mapui.content.MapTap
import org.pawtrace.core.model.Heading
import org.pawtrace.core.model.LatLonE7
import org.pawtrace.core.model.SubjectId
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MapViewModel
    @Inject
    constructor(
        private val inputs: MapInputs,
        private val users: UserLocator,
        private val assistant: SearchAssistant,
        headings: HeadingSource,
        dispatchers: DispatcherProvider,
        private val savedState: SavedStateHandle,
    ) : ViewModel() {
        private val choices = MutableStateFlow(savedState.readChoices())
        private val permissionAnswers = MutableStateFlow(0)
        private val retries = MutableStateFlow(0)
        private val channel = Channel<MapUiEffect>(Channel.BUFFERED)

        /** Until the user moves the map, it shows every animal, and it moves when there is a new one. */
        private var framed: Set<SubjectId> = emptySet()
        private var followedAt: LatLonE7? = null

        /** Where to go when its position is read, if a notification has just opened the app. */
        private var awaited: SubjectId? = null

        private val whereabouts: Flow<UserWhereabouts> =
            permissionAnswers.flatMapLatest { users.whereabouts(LocationUse.MAP) }

        val effects: Flow<MapUiEffect> = channel.receiveAsFlow()

        val state: StateFlow<MapUiState> =
            retries
                .flatMapLatest {
                    combine(inputs.scenes(), whereabouts, choices, assistant.question) { scene, user, choices, cost ->
                        scene.toUiState(user, choices, inputs.clock.now()).copy(question = cost)
                    }.catch { emit(failure(it)) }
                }.flowOn(dispatchers.default)
                .onEach(::moveCamera)
                .stateIn(viewModelScope, WHILE_VISIBLE, MapUiState())

        /** Apart from the state, because it changes many times per second. */
        val heading: StateFlow<Heading?> = headings.headings.stateIn(viewModelScope, WHILE_VISIBLE, null)

        fun onEvent(event: MapUiEvent) {
            when (event) {
                is MapUiEvent.SubjectClicked -> {
                    goTo(event.id)
                }

                is MapUiEvent.MapTapped -> {
                    onTap(event.tap)
                }

                is MapUiEvent.MapMoved -> {
                    stopMoving()
                }

                is MapUiEvent.SortChosen -> {
                    choose { it.copy(sort = event.sort) }
                }

                is MapUiEvent.CenterOnMeClicked, is MapUiEvent.UserSourceClicked -> {
                    centerOnMe(prefersPhone = event is MapUiEvent.UserSourceClicked)
                }

                is MapUiEvent.FitAllClicked -> {
                    stopMoving()
                    send(MapUiEffect.Fit(state.value.everyone()))
                }

                is MapUiEvent.FollowToggled -> {
                    toggleFollow(event.id)
                }

                // If it can not be stored, the switch goes back to where it was.
                is MapUiEvent.LayerToggled -> {
                    viewModelScope.launch {
                        inputs.settings.set(
                            event.layer.setting,
                            event.isOn,
                        )
                    }
                }

                is MapUiEvent.CardClosed -> {
                    choose { it.copy(selected = null) }
                }

                is MapUiEvent.SearchRequested -> {
                    search(event.request)
                }

                is MapUiEvent.LocationDeclined -> {
                    choose { it.copy(isLocationDeclined = true) }
                }

                is MapUiEvent.PermissionAnswered -> {
                    permissionAnswers.update { it + 1 }
                }

                is MapUiEvent.RetryClicked -> {
                    retries.update { it + 1 }
                }
            }
        }

        private fun onTap(tap: MapTap) {
            when (tap) {
                is MapTap.OnGround -> {
                    choose { it.copy(selected = null) }
                }

                is MapTap.OnSubject -> {
                    if (choices.value.selected == tap.id) send(MapUiEffect.OpenAnimal(tap.id))
                    choose { it.copy(selected = tap.id) }
                }

                is MapTap.OnGroup -> {
                    val places =
                        state.value.items
                            .filter { it.id in tap.ids }
                            .mapNotNull { it.place }
                    val areTogether = places.all { Geodesy.distanceM(places.first(), it) < TOGETHER_M }
                    send(if (areTogether) MapUiEffect.OpenList else MapUiEffect.Expand(places))
                    stopMoving()
                }
            }
        }

        private fun goTo(id: SubjectId) {
            stopMoving()
            choose { it.copy(selected = id) }
            send(MapUiEffect.CloseList)
            val place = placeOf(id)
            awaited = id.takeIf { place == null }
            place?.let { send(MapUiEffect.CenterOn(it)) }
        }

        /** @param prefersPhone if the phone can say it better, but the user has to allow it or turn it on. */
        private fun centerOnMe(prefersPhone: Boolean) {
            val now = state.value
            val solution = now.availability.solution
            val here =
                now.user
                    ?.location
                    ?.position
                    ?.takeUnless { prefersPhone && solution != null }
            stopMoving()
            send(here?.let(MapUiEffect::CenterOn) ?: solution ?: MapUiEffect.LocationIsUnknown)
        }

        private fun search(request: SearchRequest) {
            viewModelScope.launch {
                val result = assistant.handle(request)
                if (result is AppResult.Err) send(MapUiEffect.ShowError(result.error))
            }
        }

        private fun toggleFollow(id: SubjectId) {
            val isFollowed = choices.value.followed == id
            stopMoving()
            if (!isFollowed) {
                choose { it.copy(followed = id) }
                followedAt = placeOf(id)?.also { send(MapUiEffect.CenterOn(it)) }
            }
        }

        /** From now on the map only moves when the user says so. */
        private fun stopMoving() {
            savedState[IS_TOUCHED] = true
            followedAt = null
            awaited = null
            choose { it.copy(followed = null) }
        }

        private fun moveCamera(state: MapUiState) {
            val located =
                state.items
                    .filter { it.place != null }
                    .map { it.id }
                    .toSet()
            val isTouched = savedState[IS_TOUCHED] ?: false
            if (!isTouched && !framed.containsAll(located)) {
                framed = located
                send(MapUiEffect.Fit(state.everyone()))
            }
            state.items.find { it.id == awaited }?.place?.let {
                awaited = null
                send(MapUiEffect.CenterOn(it))
            }
            val place = state.items.find { it.id == state.choices.followed }?.place
            if (place != null && place != followedAt) {
                followedAt = place
                send(MapUiEffect.KeepOn(place))
            }
        }

        private fun placeOf(id: SubjectId) =
            state.value.items
                .find { it.id == id }
                ?.place

        private fun choose(change: (MapChoices) -> MapChoices) {
            choices.update(change)
            savedState.write(choices.value)
        }

        private fun send(effect: MapUiEffect) {
            channel.trySend(effect)
        }

        private companion object {
            val WHILE_VISIBLE = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000)
        }
    }

/** The user too, because the way between both is what matters. */
private fun MapUiState.everyone(): List<LatLonE7> =
    items.mapNotNull { it.place } + listOfNotNull(user?.location?.position)

/** What the user can do so that the phone knows where it is. */
private val LocationAvailability.solution: MapUiEffect?
    get() =
        when (this) {
            LocationAvailability.NO_PERMISSION -> MapUiEffect.AskForLocation
            LocationAvailability.TURNED_OFF -> MapUiEffect.LocationIsOff
            LocationAvailability.AVAILABLE -> null
        }

private fun failure(cause: Throwable): MapUiState {
    val type = cause::class.simpleName.orEmpty()
    return MapUiState(subjects = SubjectsState.Failed(AppError.Unexpected(type)))
}

private fun SavedStateHandle.readChoices() =
    MapChoices(
        sort = get<SubjectSort>(SORT) ?: SubjectSort.NEAREST,
        selected = get<String>(SELECTED)?.let(::SubjectId),
        followed = get<String>(FOLLOWED)?.let(::SubjectId),
        isLocationDeclined = get<Boolean>(IS_DECLINED) ?: false,
    )

private fun SavedStateHandle.write(choices: MapChoices) {
    set(SORT, choices.sort)
    set(SELECTED, choices.selected?.value)
    set(FOLLOWED, choices.followed?.value)
    set(IS_DECLINED, choices.isLocationDeclined)
}

private const val IS_TOUCHED = "isTouched"
private const val SORT = "sort"
private const val SELECTED = "selected"
private const val FOLLOWED = "followed"
private const val IS_DECLINED = "isLocationDeclined"

/** Closer than this, no zoom tells them apart: it is the error of the GPS. */
private const val TOGETHER_M = 15.0
