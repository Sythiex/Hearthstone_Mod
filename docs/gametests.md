# Destination GameTests

```powershell
.\gradlew.bat :fabric:runGameTestServer :neoforge:runGameTestServer --no-parallel
.\gradlew.bat :fabric:runGameTestServer :neoforge:runGameTestServer --no-parallel -PsableCompat
.\gradlew.bat :fabric:runGameTestServer :neoforge:runGameTestServer --no-parallel -PsableCompat -PrestartTest=seed
.\gradlew.bat :fabric:runGameTestServer :neoforge:runGameTestServer --no-parallel -PsableCompat -PrestartTest=verify
```

Let the seed servers finish shutting down before starting verification. `-PsableCompat` enables Sable 2.0.6. To check a specific version add `-PsableVersion=X.X.X`.
