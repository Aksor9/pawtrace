# `:app`

The application: entry point, navigation, dependency injection and the foreground service. The only module that knows the adapters.

- **`navigation/`**: the bottom bar and the typed routes (SDD §14.1). The features do not know each other: they receive functions, and `AppNavigation` knows where those lead. The task that builds a screen puts it in place of `comingSoon` and sets its `isReady`, so that published versions offer it.
- **`world/`**: where the animals come from. The collars of the user and the demo mode are two separate worlds, each with its own database, gateway and position of the user, so that simulated data can never mix with real data. Everything that Hilt gives to a screen belongs to the world that is open.
