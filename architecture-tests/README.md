# `:architecture-tests`

Tests that enforce the module boundaries of SDD §8.2 across the whole project, and that no two modules use the same resource name: Android merges the resources of every module, so one text would replace the other in the app.
