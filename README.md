# mod-login-keycloak

Copyright (C) 2023-2023 The Open Library Foundation

This software is distributed under the terms of the Apache License,
Version 2.0. See the file "[LICENSE](LICENSE)" for more information.

## Table of contents

* [Introduction](#introduction)
* [Environment Variables](#environment-variables)
    * [Secure storage environment variables](#secure-storage-environment-variables)
        * [AWS-SSM](#aws-ssm)
        * [Vault](#vault)
        * [Folio Secure Store Proxy (FSSP)](#folio-secure-store-proxy-fssp)
    * [Keycloak environment variables](#keycloak-environment-variables)
    * [Kafka environment variables](#kafka-environment-variables)
* [Loading of client IDs/secrets](#loading-of-client-idssecrets)
* [Interaction with keycloak](#interaction-with-keycloak)
    * [Authenticate with Keycloak (using user's credentials) and get back an access token and refresh token](#authenticate-with-keycloak-using-users-credentials-and-get-back-an-access-token-and-refresh-token)
    * [Get User Info](#get-user-info)
    * [Introspect Token](#introspect-token)
    * [Refresh token](#refresh-token)
    * [Logout](#logout)
    * [Reset password](#reset-password)
    * [Get Credentials](#get-credentials)
    * [Delete Credentials](#delete-credentials)

## Introduction
mod-login-keycloak provides following functionality:

* Uses keycloak token to authenticate in the okapi gateway.
* Application health and availability monitoring.

## Environment Variables

| Name                                               | Default value         | Required | Description                                                                                   |
|:---------------------------------------------------|:----------------------|:--------:|:----------------------------------------------------------------------------------------------|
| KC_URL                                             | -                     |   true   | Keycloak URL                                                                                  |
| KC_LOGIN_CLIENT_SUFFIX                             | login-application     |  false   | Keycloak client suffix                                                                        |
| DB_HOST                                            | localhost             |  false   | Postgres hostname                                                                             |
| DB_PORT                                            | 5432                  |  false   | Postgres port                                                                                 |
| DB_USERNAME                                        | postgres              |  false   | Postgres username                                                                             |
| DB_PASSWORD                                        | postgres              |  false   | Postgres username password                                                                    |
| DB_DATABASE                                        | postgres              |  false   | Postgres database name                                                                        |
| DB_CONNECTION_TIMEOUT                              | 30000                 |  false   | Maximum time in milliseconds a caller waits for a connection from the Hikari pool.            |
| DB_IDLE_TIMEOUT                                    | 600000                |  false   | Maximum time in milliseconds an idle connection stays in the Hikari pool before it is retired. |
| DB_KEEPALIVE_TIME                                  | 0                     |  false   | Interval in milliseconds at which Hikari pings idle connections to keep them alive. `0` disables keepalive. |
| DB_MAX_LIFETIME                                    | 1800000               |  false   | Maximum lifetime in milliseconds of a pooled connection. Connections are retired before this age, so they are re-established after a database restart. |
| DB_VALIDATION_TIMEOUT                              | 5000                  |  false   | Maximum time in milliseconds Hikari waits for a connection validation check.                  |
| DB_MAXPOOLSIZE                                     | 10                    |  false   | Maximum number of connections in the Hikari pool.                                             |
| DB_MINIMUM_IDLE                                    | 10                    |  false   | Minimum number of idle connections Hikari keeps in the pool.                                  |
| DB_INITIALIZATION_FAIL_TIMEOUT                     | 30000                 |  false   | Time in milliseconds Hikari waits for the first database connection at startup before failing pool initialization. |
| DB_LEAK_DETECTION_THRESHOLD                        | 60000                 |  false   | Time in milliseconds after which Hikari logs a warning for a connection that is not returned to the pool. |
| KC_CONFIG_STORE_TYPE                               | ephemeral             |  false   | Secure storage type                                                                           |
| ENV                                                | folio                 |  false   | Environment name                                                                              |
| KC_CONFIG_TTL                                      | 3600s                 |  false   | Client credentials expiration timeout                                                         |
| KC_ADMIN_TOKEN_CACHE_REFRESH_PRIOR_EXPIRATION_SEC  | 25                    |  false   | Specifies the amount of seconds for a cache entry invalidation prior to the token expiration  |
| KC_ADMIN_PASSWORD                                  | keycloak_system_admin |   true   | Keycloak admin password                                                                       |
| X_OKAPI_TOKEN_HEADER_ENABLED                       | false                 |  false   | Enable `x-okapi-token` header for login similar API methods                                   |
| LOGIN_COOKIE_SAMESITE                              | None                  |  false   | Value for the `SameSite` attribute in a cookie header                                         |
| login.cookie.samesite                              | None                  |  false   | Alias for `LOGIN_COOKIE_SAMESITE`                                                             |

### Secure storage environment variables

| Name                | Default value | Description                                                                                                                                                    |
|:--------------------|:--------------|:---------------------------------------------------------------------------------------------------------------------------------------------------------------|
| SECURE_STORE_ENV    | folio         | First segment of the secure store key, for example `prod` or `test`. Defaults to `folio`. In Ramsons and Sunflower defaults to ENV with fall-back `folio`.     |

#### AWS-SSM

Required when `SECRET_STORE_TYPE=AWS_SSM`

| Name                                          | Default value | Description                                                                                                                                                    |
|:----------------------------------------------|:--------------|:---------------------------------------------------------------------------------------------------------------------------------------------------------------|
| SECRET_STORE_AWS_SSM_REGION                   | -             | The AWS region to pass to the AWS SSM Client Builder. If not set, the AWS Default Region Provider Chain is used to determine which region to use.              |
| SECRET_STORE_AWS_SSM_USE_IAM                  | true          | If true, will rely on the current IAM role for authorization instead of explicitly providing AWS credentials (access_key/secret_key)                           |
| SECRET_STORE_AWS_SSM_ECS_CREDENTIALS_ENDPOINT | -             | The HTTP endpoint to use for retrieving AWS credentials. This is ignored if useIAM is true                                                                     |
| SECRET_STORE_AWS_SSM_ECS_CREDENTIALS_PATH     | -             | The path component of the credentials endpoint URI. This value is appended to the credentials endpoint to form the URI from which credentials can be obtained. |

#### Vault

Required when `SECRET_STORE_TYPE=VAULT`

| Name                                    | Default value | Description                                                                         |
|:----------------------------------------|:--------------|:------------------------------------------------------------------------------------|
| SECRET_STORE_VAULT_TOKEN                | -             | token for accessing vault, may be a root token                                      |
| SECRET_STORE_VAULT_ADDRESS              | -             | the address of your vault                                                           |
| SECRET_STORE_VAULT_ENABLE_SSL           | false         | whether or not to use SSL                                                           |
| SECRET_STORE_VAULT_PEM_FILE_PATH        | -             | the path to an X.509 certificate in unencrypted PEM format, using UTF-8 encoding    |
| SECRET_STORE_VAULT_KEYSTORE_PASSWORD    | -             | the password used to access the JKS keystore (optional)                             |
| SECRET_STORE_VAULT_KEYSTORE_FILE_PATH   | -             | the path to a JKS keystore file containing a client cert and private key            |
| SECRET_STORE_VAULT_TRUSTSTORE_FILE_PATH | -             | the path to a JKS truststore file containing Vault server certs that can be trusted |

#### Folio Secure Store Proxy (FSSP)

Required when `SECRET_STORE_TYPE=FSSP`

| Name                                   | Default value         | Description                                          |
|:---------------------------------------|:----------------------|:-----------------------------------------------------|
| SECRET_STORE_FSSP_ADDRESS              | -                     | The address (URL) of the FSSP service.               |
| SECRET_STORE_FSSP_SECRET_PATH          | secure-store/entries  | The path in FSSP where secrets are stored/retrieved. |
| SECRET_STORE_FSSP_ENABLE_SSL           | false                 | Whether to use SSL when connecting to FSSP.          |
| SECRET_STORE_FSSP_TRUSTSTORE_PATH      | -                     | Path to the truststore file for SSL connections.     |
| SECRET_STORE_FSSP_TRUSTSTORE_FILE_TYPE | -                     | The type of the truststore file (e.g., JKS, PKCS12). |
| SECRET_STORE_FSSP_TRUSTSTORE_PASSWORD  | -                     | The password for the truststore file.                |

### Keycloak environment variables

Keycloak all configuration properties: https://www.keycloak.org/server/all-config

| Name                              | Description                                                                                                                                                                |
|:----------------------------------|:---------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| KC_HOSTNAME                       | Keycloak hostname, will be added to returned endpoints, for example for openid-configuration                                                                               |
| KC_ADMIN                          | Initial admin username                                                                                                                                                     |
| KC_ADMIN_PASSWORD                 | Initial admin password                                                                                                                                                     |
| KC_DB                             | Database type                                                                                                                                                              |
| KC_DB_URL_DATABASE                | Sets the database name of the default JDBC URL of the chosen vendor. If the DB_URL option is set, this option is ignored.                                                  |
| KC_DB_URL_HOST                    | Sets the hostname of the default JDBC URL of the chosen vendor. If the DB_URL option is set, this option is ignored.                                                       |
| KC_DB_URL_PORT                    | Sets the port of the default JDBC URL of the chosen vendor. If the DB_URL option is set, this option is ignored.                                                           |
| KC_DB_USERNAME                    | Database Username                                                                                                                                                          |
| KC_DB_PASSWORD                    | Database Password                                                                                                                                                          |
| KC_PROXY                          | The proxy address forwarding mode if the server is behind a reverse proxy. Possible values are: edge, reencrypt, passthrough. https://www.keycloak.org/server/reverseproxy |
| KC_HOSTNAME_STRICT                | Disables dynamically resolving the hostname from request headers. Should always be set to true in production, unless proxy verifies the Host header.                       |
| KC_HOSTNAME_PORT                  | The port used by the proxy when exposing the hostname. Set this option if the proxy uses a port other than the default HTTP and HTTPS ports. Defaults to -1.               |
| KC_CLIENT_TLS_ENABLED             | Enables TLS for keycloak clients.                                                                                                                                          |
| KC_CLIENT_TLS_TRUSTSTORE_PATH     | Truststore file path for keycloak clients.                                                                                                                                 |
| KC_CLIENT_TLS_TRUSTSTORE_PASSWORD | Truststore password for keycloak clients.                                                                                                                                  |
| KC_CLIENT_TLS_TRUSTSTORE_TYPE     | Truststore file type for keycloak clients.                                                                                                                                 |

### Kafka environment variables

Kafka all configuration properties: https://kafka.apache.org/documentation/#configuration

| Name                                 | Default value | Description                                                                                       |
|:-------------------------------------|:--------------|:--------------------------------------------------------------------------------------------------|
| KAFKA_HOST                           | kafka         | Kafka broker hostname                                                                             |
| KAFKA_PORT                           | 9092          | Kafka broker port                                                                                 |
| KAFKA_SECURITY_PROTOCOL              | PLAINTEXT     | Kafka security protocol                                                                           |
| KAFKA_SSL_KEYSTORE_PASSWORD          | -             | Kafka keystore password                                                                           |
| KAFKA_SSL_KEYSTORE_LOCATION          | -             | Kafka keystore location                                                                           |
| KAFKA_SSL_TRUSTSTORE_PASSWORD        | -             | Kafka truststore password                                                                         |
| KAFKA_SSL_TRUSTSTORE_LOCATION        | -             | Kafka truststore location                                                                         |
| KAFKA_PRODUCER_TENANT_COLLECTION     | -             | Tenant collection name for logout topics, e.g. `ALL`; must match `[A-Z][A-Z0-9]{0,30}`. If unset, empty or `false`, per-tenant topics are used. `true` is supported for backward compatibility and means `ALL`. Any other value fails the module startup. |
| KAFKA_LOGOUT_TOPIC_PARTITIONS        | 1             | Number of partitions for logout topic                                                             |
| KAFKA_LOGOUT_TOPIC_REPLICATION_FACTOR| -             | Replication factor for logout topic                                                               |


## Loading of client IDs/secrets

The module pulls client_secret for client_id from AWS Parameter store, Vault or other reliable secret storages when they
are required for login. The credentials are cached for 3600s.

## Interaction with keycloak

### Authenticate with Keycloak (using user's credentials) and get back an access token and refresh token
```shell
curl -XPOST \
-H "Content-Type: application/x-www-form-urlencoded" \
--data-urlencode "username=$username" \
--data-urlencode "password=$password" \
--data-urlencode "client_id=$clientId" \
--data-urlencode "client_secret=$clientSecret" \
--data-urlencode "grant_type=password" \
--data-urlencode "scope=openid profile email" \
"$keycloakUrl/realms/$tenantId/protocol/openid-connect/token"
```

### Get User Info
```shell
curl -XGET \
-H "Content-Type: application/x-www-form-urlencoded" \
-H "Authorization: Bearer $accessToken" \
"$keycloakUrl/realms/$tenantId/protocol/openid-connect/userinfo"
```

### Introspect Token
```shell
curl -XPOST \
-H "Content-Type: application/x-www-form-urlencoded" \
--data-urlencode "token=$accessToken" \
--data-urlencode "client_id=$clientId" \
--data-urlencode "client_secret=$clientSecret" \
"$keycloakUrl/realms/$tenantId/protocol/openid-connect/token/introspect"
```

### Refresh token
```shell
curl -XPOST \
-H "Content-Type: application/x-www-form-urlencoded" \
--data-urlencode "refresh_token=$refreshToken" \
--data-urlencode "client_id=$clientId" \
--data-urlencode "client_secret=$clientSecret" \
--data-urlencode "grant_type=refresh_token" \
"$keycloakUrl/realms/$tenantId/protocol/openid-connect/token"
```

### Logout
```shell
curl -XPOST \
-H "Content-Type: application/x-www-form-urlencoded" \
--data-urlencode "refresh_token=$refreshToken" \
--data-urlencode "client_id=$clientId" \
--data-urlencode "client_secret=$clientSecret" \
"$keycloakUrl/realms/$tenantId/protocol/openid-connect/logout"
```

### Reset password
```shell
curl -XPUT \
-H "Content-Type: application/json" \
-H "Authorization: $KEYCLOAK_TOKEN" \
--data-raw '{
    "temporary": false,
    "type": "password",
    "value": "demouser"
}'
"$keycloakUrl/admin/realms/$tenantId/users/{userId}/reset-password"
```

### Get Credentials
```shell
curl -XGET \
-H "Content-Type: application/json" \
-H "Authorization: $KEYCLOAK_TOKEN" \
"$keycloakUrl/admin/realms/$tenantId/users/{userId}/credentials"
```

### Delete Credentials
```shell
curl -XDELETE \
-H "Content-Type: application/json" \
-H "Authorization: $KEYCLOAK_TOKEN" \
"$keycloakUrl/admin/realms/$tenantId/users/{userId}/credentials/{credentialId}"
```
