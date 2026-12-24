# `:feature:onboarding`

The welcome screen (UJ-01): what the app does, the disclaimer of SDD §15.4 and the choice between the demo mode and the animals of the user.

The screen only stores the choice in `demo.animalSource`. `:app` observes that setting and opens the matching world, so the settings screen will be able to start and leave the demo in the same way.

The buttons are at the end of the page on purpose: with a small screen or a large font, whoever decides has gone past the disclaimer.
