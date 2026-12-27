# profiles-professionals-service — MS5 Profils et professionnels

| Item            | Value |
|-----------------|-------|
| Owner           | Nader Ayedi |
| Port            | 8085 |
| Database        | H2 in memory (`profiles_db`), filled at startup with 3 profiles (ids 1, 2, 3) |
| Name in Eureka  | `PROFILES-PROFESSIONALS-SERVICE` |
| Stack           | Spring Boot 3.5.16, Spring Cloud 2025.0.0, Java 17 |

Current content: a minimal **provider** of user profiles, so MS1 can call it with
OpenFeign (workshop 3). MS1 reads buyers and sellers with `GET /api/profiles/{id}`.

| Method | Path | What it does |
|--------|------|--------------|
| GET  | `/api/profiles`      | Lists the profiles |
| GET  | `/api/profiles/{id}` | One profile, 404 when unknown |
| POST | `/api/profiles`      | Creates a profile (`firstName`, `lastName`, `email` required) |

```bash
cd Backend/profiles-professionals-service
mvnw.cmd spring-boot:run        # Windows
./mvnw spring-boot:run          # macOS / Linux
```

H2 console: http://localhost:8085/h2-console (JDBC URL `jdbc:h2:mem:profiles_db`, user `sa`).
