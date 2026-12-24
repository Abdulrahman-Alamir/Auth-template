Auth-templateSpring Boot authentication starter: email/password login, short-lived JWT access tokens, and rotating refresh tokens stored as SHA-256 hashes in PostgreSQL.Status: starter snapshot, not production-ready. This file reflects the current repository state as-is (including legacy/leftover files retained for evaluation). Read Security Notes before reusing it.Security Alert: A refresh token was committed in request.http. Treat it as exposed: revoke/rotate it in the database immediately, remove it from the working tree, and consider rewriting Git history before keeping the repository public.StackComponentVersionJava21Spring Boot4.2.1 (Web MVC, Security, Data JPA, Validation)JJWT0.12.6PostgreSQL17 (postgres:17-alpine)BuildMaven Wrapper (Maven 3.10.2)Architecture and Auth FlowHTTP sessions are disabled. Refresh tokens are server-side state, and every request with a Bearer token also loads the user from the database.Register / login returns accessToken, refreshToken, and tokenType: "Bearer".Access token: signed JWT, 15 minutes. Claims: sub (email), role, iat, exp. The HMAC algorithm follows the secret's length.Protected request: JwtAuthenticationFilter verifies the token and loads the user by email.Refresh: the old refresh token is revoked and a new pair is issued. Lifetime is 14 days from each rotation, with no absolute cap.Reuse: presenting a revoked refresh token revokes all of that user's refresh tokens.Logout: revokes refresh tokens only. An issued access token stays valid until it expires.Project Structuresrc/main/java/com/abdo/log/
├── LogApplication.java
├── Appuser/        AppUser, AppUserRole, AppRepository, AppUserService
├── config/         SecurityConfig, GlobalExceptionHandler, OAuth2SuccessHandler (not wired)
├── jwt/            AuthController, JwtService, JwtAuthenticationFilter, JwtProperties, DTOs
├── tokens/         RefreshToken*, OAuthExchangeCode* (not exposed)
└── Registration/   Legacy stub
src/main/resources/application.yml
docker-compose.yml       PostgreSQL only (the app is not containerized)
request.http             Sample requests (contains an exposed refresh token)
Auth-template-final/     Stray folder present in current snapshot
PrerequisitesJDK 21 (the build passes --enable-preview with source level 21, so use exactly 21)Docker with Compose v2curl and openssl for the examplesEnvironment VariablesVariableRequiredDefaultPurposeJWT_SECRETYesnoneHMAC key. Use at least 32 random charactersDB_URLNojdbc:postgresql://localhost:5434/log-postgresJDBC URLDB_USERNAMENopostgresDatabase userDB_PASSWORDSet itinsecure committed fallbackUsed by the app and ComposeCORS_ALLOWED_ORIGINSNohttp://localhost:3000Comma-separated originsA secret of 32 or more characters is used as raw UTF-8 bytes, even if it looks like Base64. Shorter values are Base64-decoded and must yield at least 32 bytes.Other settings:PropertyDefaultPurposeapp.jwt.access-token-expiration-ms900000Access token lifetimeapp.jwt.refresh-token-days14Refresh token lifetimeapp.security.expose-jwt-errorsfalseReturn JWT error detail in 401s. Keep off in productionLocal SetupCreate .env (already git-ignored):cat > .env <<EOF
DB_PASSWORD=$(openssl rand -hex 24)
JWT_SECRET=$(openssl rand -base64 48)
CORS_ALLOWED_ORIGINS=http://localhost:3000
EOF
Start the database, export the variables (Spring Boot does not read .env here), and run:docker compose up -d
set -a; . ./.env; set +a
sh mvnw spring-boot:run
The app listens on http://localhost:8080. PostgreSQL is published on port 5434. Hibernate creates and updates the tables (ddl-auto: update).PostgreSQL applies the password only when the volume is first created. To reset a local database (deletes all data): docker compose down -v.Tests (only a context-load test; needs the database running and the variables exported):sh mvnw test
API EndpointsMethodPathAuthBodySuccessPOST/api/v1/auth/registerPublicname, username, email, password201 + token pairPOST/api/v1/auth/loginPublicemail, password200 + token pairPOST/api/v1/auth/refreshPublicrefreshToken200 + new pairPOST/api/v1/auth/logoutPublicrefreshToken204, even if unknownPOST/api/v1/auth/logout-allBearernone204POST/api/v1/registrationBearerany registration JSONLegacy stub, returns worksVerificationBASE=http://localhost:8080/api/v1

curl -i "$BASE/auth/register" -H 'Content-Type: application/json' \
  -d '{"name":"Test User","username":"test","email":"test@example.com","password":"<a-long-test-password>"}'

curl -i "$BASE/auth/login" -H 'Content-Type: application/json' \
  -d '{"email":"test@example.com","password":"<a-long-test-password>"}'

ACCESS='<accessToken>'
REFRESH='<refreshToken>'

# Proves the access token is accepted
curl -i -X POST "$BASE/registration" -H "Authorization: Bearer $ACCESS" \
  -H 'Content-Type: application/json' -d '{}'

curl -i "$BASE/auth/refresh" -H 'Content-Type: application/json' \
  -d "{\"refreshToken\":\"$REFRESH\"}"

# Run the refresh command a second time to see reuse detection (409)

curl -i "$BASE/auth/logout-all" -X POST -H "Authorization: Bearer $ACCESS"

Error ResponsesHandled errors use application/problem+json.

CaseStatusField validation failure (includes an errors map)400Bad credentials, locked or disabled at login401Invalid or expired refresh token401Missing or invalid access token401Email already registered409Refresh token reuse409Unhandled errors (for example malformed JSON) are not covered. Because /error is not public, anonymous callers are likely to see 401 instead of the real status.

Security Notes and Known LimitationsIn place: BCrypt hashing, random 48-byte refresh tokens stored hashed, rotation with reuse detection, explicit CORS origins, CSRF disabled for header-based Bearer authentication.Not in place:Locked or disabled users are blocked at login only, not on existing access tokens or on refresh.email has no database unique constraint, so concurrent sign-ups can create duplicates.
Refresh rotation is not safe under concurrent requests.No rate limiting, account lockout, password strength rules, email verification, or password reset.No iss, aud, jti, or key rotation support.Expired tokens are never purged.No schema migrations.Google or other OAuth2 login does not work: the handler and exchange-code classes are not connected.The mail dependency is unused. There is no Swagger UI, although its paths are permitted.No TLS; terminate it at a reverse proxy.A refresh token was committed in request.http. Treat it as exposed.Roadmap and Cleanup ChecklistCritical[ ] Enforce enabled/locked status in the JWT filter and in refresh[ ] Add a unique constraint on normalized email[ ] Make rotation atomicHigh[ ]
Revoke/rotate the exposed token in request.http in the database, delete the file, and purge it from Git history (deleting the file alone is not enough)[ ] Remove the default password;
bind PostgreSQL to 127.0.0.1[ ] Add rate limiting and password rules[ ] Replace broad IllegalArgumentException / IllegalStateException handlers with domain exceptions[ ] Finish OAuth2 with verified-email checks, or delete it[ ] Add Flyway and set ddl-auto: validate[ ] Add integration tests with TestcontainersCleanup[ ] Remove Registration/, the Log gitlink, and Auth-template-final/[ ] Remove unused mail and OAuth2 dependencies, and --enable-preview[ ] Mark mvnw executable: git update-index --chmod=+x mvnw[ ] Add iss/aud validation and expired-token cleanup[ ] Add a Dockerfile, health checks, and CI
