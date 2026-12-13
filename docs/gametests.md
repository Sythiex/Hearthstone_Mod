# Destination GameTests

```powershell
.\gradlew.bat :fabric:runGameTestServer :neoforge:runGameTestServer --no-parallel
.\gradlew.bat :fabric:runGameTestServer :neoforge:runGameTestServer --no-parallel -PsableCompat
.\gradlew.bat :fabric:runGameTestServer :neoforge:runGameTestServer --no-parallel -PsableCompat -PrestartTest=seed
.\gradlew.bat :fabric:runGameTestServer :neoforge:runGameTestServer --no-parallel -PsableCompat -PrestartTest=verify
```

`-PsableCompat` enables Sable 2.0.6. To run 2.0.4 add `'-PsableVersion=2.0.4'`.

Each loader keeps worlds under its own `build/gametest-runs/` directory, separated by Sable version, with a separate directory for runs without Sable. Ordinary runs reuse a world only after tests pass and the server finishes saving and shutting down. Add `-PfreshGameTestWorld` for a clean validation run.

The restart test uses a separate world. Run `seed` first, then run `verify` with the same loader and Sable version. Direct IDE launches use `build/gametest-ide/<profile>/<suite>/` in each loader project.

Avoid overlapping Gradle invocations for the same loader, Sable version (or no Sable), and suite. Two runs can select the same world before either starts. `--no-parallel` only applies within one invocation.

Failed or interrupted Gradle runs are preserved until the build directory is cleaned. A plot collision, failed sublevel load, storage error, or shutdown exception fails the Gradle task and prevents world reuse even if the server reports that its assertions passed. Rerun both stages if a restart test fails.
