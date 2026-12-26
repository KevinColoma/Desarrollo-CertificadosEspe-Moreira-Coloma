# SIGI Certificados - Backend

Spring Boot 3 API for the certificados module.

See the repository root `README.md` for setup, Oracle, profiles and endpoints.

## Commands

```bash
./gradlew bootRun
./gradlew build
```

Default profile: `mock` (simulated authentication + local Oracle XE).

WSO2 profile:

```bash
./gradlew bootRun --args='--spring.profiles.active=wso2'
```
