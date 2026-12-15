# GeoServer GitConfig

A native GeoServer vanilla Web UI extension for saving and recovering catalog configurations. Git is an internal implementation detail: the main **Configuration History** page uses catalog-oriented language for pending changes, saved versions and restoration, while technical operations remain under **Advanced diagnostics**. It embeds `jgit-config-wicket` and uses `jgit-config` directly. No standalone server, REST API or duplicated Git logic.

## Catalog history for GeoServer administrators

Managing a GeoServer catalog eventually raises a practical question: how can
its configuration be versioned and safely restored? Git provides a sound
foundation, but staging, commits, branches, resets, and working trees are not
the language most map-server administrators should need for routine catalog
management.

GeoServer GitConfig translates that workflow into catalog-oriented operations:

- See whether the catalog contains unsaved changes.
- Review the files affected by those changes.
- Save the current catalog as a named version.
- Browse previously saved versions and inspect what changed.
- Restore the catalog to a previous state without deleting later history.
- Detect changes made through both the GeoServer Web UI and REST API.

REST operations are not committed automatically. They modify the same Data
Directory and therefore appear as pending changes that an administrator can
review and consolidate into a saved version.

## Demo

[![GeoServer GitConfig Cloud catalog history demonstration](docs/media/geoserver-gitconfig-cloud-demo.webp)](https://geoverse.dev/geoserver-gitconfig.html#demo)

The animated preview shows the acceptance flow running against GeoServer Cloud:
catalog changes are detected, reviewed, saved, and restored, with the resulting
catalog behavior verified through GeoServer. [Watch the full video with
controls on geoverse.dev](https://geoverse.dev/geoserver-gitconfig.html#demo).

## Reusable architecture

The implementation is intentionally split into three projects:

- [`jgit-config`](https://github.com/geoverse-dev/jgit-config) provides the
  GeoServer-independent Java API for inspecting, versioning, and restoring
  filesystem configuration.
- [`jgit-config-wicket`](https://github.com/geoverse-dev/jgit-config-wicket)
  provides reusable Apache Wicket components for status, history, changes,
  diffs, and restoration workflows.
- `geoserver-gitconfig` connects those libraries to the GeoServer catalog,
  administrator authorization, Web UI, lifecycle, and GeoServer Cloud event
  bus.

This separation keeps Git operations out of the GeoServer integration and
makes the same configuration-history model reusable in other Java applications.

## Build
Java 17, Maven, GeoServer 3.0.2 baseline. The matching host stack includes Wicket 10.11.0 and Jakarta Servlet. Install `dev.geoverse:jgit-config:0.1.0` and `jgit-config-wicket:0.1.0` locally (core first) when building from source. Then run `mvn clean verify`. Override `-Dgeoserver.version=...` only after checking Wicket, Jakarta Servlet, Spring and security compatibility. The plugin ZIP is in `target/`. Stop GeoServer, back up its data directory, inspect the ZIP for duplicate dependency versions, unpack JARs into `WEB-INF/lib`, restart. Find **Configuration History** in the server menu.

Use `make verify` for the vanilla extension and `make cloud-verify` for the
separate GeoServer Cloud adapter. `make verify-all` runs both and produces the
vanilla ZIP under `target/` and the Cloud ZIP under `cloud/target/`.

## GeoServer Cloud

GeoServer Cloud support is provided by the separate
`dev.geoverse:geoserver-gitconfig-cloud` Spring Boot adapter. It activates only
on the Web UI service when all of these are true:

```properties
geoserver.service.webui.enabled=true
geoserver.extension.gitconfig.enabled=true
geoserver.backend.data-directory.enabled=true
geoserver.backend.pgconfig.enabled=false
geoserver.bus.enabled=true
spring.cloud.bus.enabled=true
```

The Cloud bundle is intended for `/opt/additional_libs` on the Web UI service.
It supports only a shared Data Directory backend. Enabling GitConfig with
`pgconfig`, no backend, or both backends aborts startup with a sanitized error;
explicitly disabling either event bus is also rejected. A restore uses GeoServer
Cloud's standard `ReloadEvent` over Spring Cloud Bus to reload the catalog in
the other services. GitConfig disabled does not affect either backend. Cloud
support is gated by the image-level distributed E2E described below. See
[`docs/GEOSERVER-CLOUD.md`](docs/GEOSERVER-CLOUD.md).

GeoServer Cloud support applies only to the shared Data Directory catalog
profile. It is deliberately incompatible with `pgconfig`: filesystem Git
history and a database-backed catalog are different storage models and must not
be combined. Catalog mutations and restores still require an appropriate
maintenance window and a single designated writer.

The build enforces at least 85% line and branch coverage with JaCoCo. Repository-local
commands are available through `make test`, `make coverage`, `make verify`, and
`make clean`. The HTML report is generated at `target/site/jacoco/index.html`.

## Safety
Default read-only; initialization and writes require `-Dgeoserver.gitconfig.maintenance=true` **and** external isolation of all other writers and requests. This flag is an operator assertion, not a lock. Use a disposable instance first. Remote operations and raw diff/file content are disabled pending security hardening. The strict initial policy rejects credential-like content (including encrypted passwords), and unfamiliar file types. Move geographic data outside the data directory. Do not use production until the acceptance tests in docs pass.

Published binaries are release-specific and must pass the unit, coverage,
packaging and image-level acceptance gates. See `CHANGELOG.md`,
docs/SPECIFICATION.md and docs/SECURITY.md.

## Security and Operational Considerations

- Never commit passwords, credentials, tokens, private keys, or sensitive personal data to Git.
- Restrict access to configuration repositories and their history.
- Use trusted and appropriately secured remote Git repositories.
- Review configuration files before publishing or synchronizing repositories.
- Deleting a file from the current configuration does not remove it from Git history.
- Review the [security policy](SECURITY.md), [privacy information](PRIVACY.md), [support policy](SUPPORT.md), and [disclaimer](DISCLAIMER.md).

### Git credentials

Never store a Git password or token in `gitconfig.properties`, the GeoServer data
directory, logs, or repository history. Remote operations are disabled in the
current GeoServer integration. If a deployment adds them, credentials must come
from an external credential provider or process environment and be passed to the
Git client only in memory. The file in
[`examples/gitconfig.properties.example`](examples/gitconfig.properties.example)
contains deployment-tool placeholders, not secrets; do not copy resolved values
into a versioned directory. Local `gitconfig.properties`, `.env` and
`*.local.properties` files are ignored defensively.

This software is provided "as is", without warranties or guarantees, subject to the terms of the Apache License 2.0. Users are responsible for evaluating its suitability, security, configuration, deployment, and regulatory compliance.

This software is not designed, tested, or certified for safety-critical or mission-critical applications.

To the extent permitted by applicable law, the authors and maintainers assume no liability for damages resulting from the use, misuse, modification, or integration of this software into other systems.
