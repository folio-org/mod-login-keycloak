## Version `v4.0.5` (IN PROGRESS)
* Fix - Insufficient checks before password reset (MODLOGINKC-88)

## Version `v4.0.4` (20.10.2026)
* Trillium CSP#1 - Upgrade to SpringBoot 4.1 ([MODLOGINKC-86](https://folio-org.atlassian.net/browse/MODLOGINKC-86))

## Version `v4.0.3` (15.10.2026)
* Add DeployConfig.json to mod-login-keycloak (ADR-0013 Configuration Management) ([MODLOGINKC-76](https://folio-org.atlassian.net/browse/MODLOGINKC-76))

## Version `v4.0.2` (28.09.2026)
* Align KAFKA_PRODUCER_TENANT_COLLECTION with the string value used by other FOLIO modules. (MODLOGINKC-81)

## Version `v4.0.1` (29.05.2026)
* Delete the Log4j configuration so the logging settings are automatically inherited from `folio-spring-base`. (MODLOGINKC-67)
* Preserve 401 Unauthorized for invalid login attempts after upgrading from Keycloak 26.5.7 to 26.6.2 (MODLOGINKC-71)

## Version `v4.0.0` (16.04.2026)
* Adopt APPPOCTOOL-85 Kafka producer module split by moving from `folio-integration-kafka` to `folio-kafka-producer` (APPPOCTOOL-85)
* Fix parameter names and typos in README curl examples (MODLOGINKC-51)
* User can't log in due to invalid token error (MODLOGINKC-44)
* Introduce configuration for FSSP (APPPOCTOOL-59)
* Use SECURE_STORE_ENV, not ENV, for secure store key(MODLOGINKC-48)
* Change log level from info to debug in some logging (MODLOGINKC-54)
* Register JacksonProvider in ResteasyClient Keycloak for TLS connections (KEYCLOAK-90)
* Add configurable tenant collection mode for Kafka logout events (MODLOGINKC-56)
* Improper response from GET /authn/credentials-existence when authUser don't exist. (MODLOGINKC-60)
* Improve caching mechanisms to automatically calculate TTL (MODLOGINKC-59)
* Add logging for password creation, update, reset (MODLOGINKC-61)
* Use GitHub Workflows for Maven (MODLOGINKC-62)

## Version `v3.0.0` (12.03.2025)
* Update mod-login-keycloak Java 21 (MODLOGINKC-43)

## Version `v2.0.0` (01.11.2024)
* Increase keycloak-admin-client to v25.0.6 (KEYCLOAK-24)
* JIT AuthUser creation in POST /authn/update (MODLOGINKC-34)
* Post request to /authn/login-with-expirity return 400 when keycloak return 401 (MODLOGINKC-35)

## Version `v1.5.0` (24.09.2024)
* JIT AuthUser creation in POST /authn/credentials (MODLOGINKC-17)

## Version `v1.4.4` (30.08.2024)
* Support cross tenant token refreshing (EUREKA-255)
---

## Version `v1.4.3` (15.07.2024)
* Implement stub for authtoken and authtoken2 interfaces (MODLOGINKC-27)
---

## Version `v1.4.2` (10.07.2024)
* Add kafka producer for sending logout events (MODLOGINKC-19)
* Upgrade keycloak to v25.0.1 (KEYCLOAK-11)
* Handle cookie invalidation in filter and response advice (MODLOGINKC-23)
---

## Version `v1.4.1` (20.06.2024)
* Invalidate cookies upon failed token exchange (MODLOGINKC-23)
* Pack application to Docker Image and push it to ECR (RANCHER-1515)
* Apply OkHttpClient creation and build SslContext from app-poc-tools lib with support of keystore custom type and public trusted certs (APPPOCTOOL-20)
---

## Version `v1.4.0` (25.05.2024)
* Update dependencies

---

## Version `v1.3.0` (16.04.2024)
* Added HTTPS access to Keycloak (MODLOGINKC-12)

---
## Version `v1.2.0` (26.03.2024)
* Provide an expired cookie header upon logout (MODLOGINKC-15).

---
## Version `v1.1.0` (27.02.2024)
### Changes:
* Changed refresh token cookie path (MODLOGINKC-10).
