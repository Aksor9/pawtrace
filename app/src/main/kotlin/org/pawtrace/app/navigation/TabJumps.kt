package org.pawtrace.app.navigation

import androidx.navigation.NavController

// What a screen of another tab leads to. Going back from there stays in the new tab.

internal fun NavController.openGateways() {
    open(Tab.MORE)
    open(Route.Gateways)
}

internal fun NavController.openOfflineMaps() {
    open(Tab.MORE)
    open(Route.OfflineMaps)
}

internal fun NavController.openPlaces() {
    open(Tab.MORE)
    open(Route.Places)
}

internal fun NavController.openReport() {
    open(Tab.MORE)
    open(Route.Report)
}

internal fun NavController.addSubject() {
    open(Tab.ANIMALS)
    open(Route.EditSubject())
}

internal fun NavController.newOuting() {
    open(Tab.OUTINGS)
    open(Route.NewOuting)
}
