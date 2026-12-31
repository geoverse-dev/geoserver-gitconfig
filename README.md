# GeoServer GitConfig

A native GeoServer vanilla Web UI extension for saving and recovering catalog configurations. Git is an internal implementation detail: the main **Configuration History** page uses catalog-oriented language for pending changes, saved versions and restoration, while technical operations remain under **Advanced diagnostics**. It embeds `jgit-config-wicket` and uses `jgit-config` directly. No standalone server, REST API or duplicated Git logic.

## Catalog history for GeoServer administrators

### v0.3.0 candidate

Pending and saved configuration can be reviewed with bounded, escaped previews
and a two-version comparison. XML catalog references are checked before saving,
publishing or exporting, with blockers separated from warnings. Validation does
not open external data sources or prove every service setting is correct.
Download selected snapshots without Git metadata or protected configuration;
permissions and policy are checked again on the download request.

Operations executed through GitConfig record authenticated user, timestamp,
action, immutable revision and outcome in `.git/gitconfig-audit.jsonl`. Audit
metadata is excluded from Git and exports; arbitrary Web UI/REST filesystem
changes are not attributed to an actor by this log. Archive it operationally
before its 8 MiB bound is reached. Audit failure blocks/reports the operation;
there is no atomic transaction between Git and the audit file.

The global indicator includes local revision/pending state, the last observed
remote state and activation/recovery result. It never fetches a remote silently.
See [release preparation and rollback](docs/RELEASE.md) before publication.

### Development: external credentials for v0.3.0

Run `make setup` to create a local `.env` from `.env.example` with mode `0600`.
An existing `.env` is preserved. This file is ignored by Git and must remain
outside the GeoServer Data Directory. Configure
`GEOSERVER_GITCONFIG_REMOTE_NAME`, `GEOSERVER_GITCONFIG_REMOTE_URL`,
`GEOSERVER_GITCONFIG_REMOTE_USERNAME` and `GEOSERVER_GITCONFIG_REMOTE_TOKEN`
locally. Have your deployment launcher inject
these variables into the GeoServer process; Java does not read `.env` files
automatically. Restart the process after changing its environment.

`EnvironmentCredentials` reads values on demand and returns closeable credentials
without storing secrets in GeoServer configuration, Git configuration or Wicket
state. Environment variables are visible to the process and authorized operating
system/container administrators; they are not a secret vault. JVM environment
strings cannot be reliably erased. Prefer a deployment secret provider for
production when available.

The normal workflow uses the local Data Directory repository. Leaving the URL
empty keeps synchronization disabled. An approved HTTPS URL enables remote
checks; `GEOSERVER_GITCONFIG_REMOTE_PUBLISH=true` enables explicit publication,
and `GEOSERVER_GITCONFIG_REMOTE_UPDATE=true` enables fast-forward activation
during externally isolated maintenance. Credentials are optional for anonymous
access; configure both username and token for authenticated access.

The history page offers **Check remote**, **Publish saved versions**, and
**Apply remote update**. Checks fetch metadata without changing the active
catalog. Publishing sends saved versions, including their policy-validated
history. Activation requires a clean working tree; divergence is rejected.
Saving a version remains local and never publishes implicitly. Status describes
the last observed remote state; checking is always an explicit action.

The host pins the exact destination and validates the actual transport URI.
HTTP redirects and URL rewrite/URL-specific transport overrides are rejected;
TLS verification is enabled. Transport inactivity timeout is 30 seconds, not a
guaranteed total duration for a large transfer. No remote secrets are persisted
in Git configuration. The repository may retain its non-secret remote URL.

Workspace vanilla and Cloud fixtures inject this `.env` through Compose
`env_file` (override `GITCONFIG_ENV_FILE` for another location). Only the Cloud
Web UI writer receives these values. The process must be recreated after an
environment change. Other deployments should inject the same environment
variables using their launcher or secret manager.

In Cloud `datadir`, all nodes see one shared NFS Data Directory and repository.
Only the designated Web UI writer performs GitConfig operations. Independent
clones per node and automatic background synchronization are outside this flow.

Activation now verifies saved catalog identities and layer bindings after reload.
If verification fails, it restores and verifies the previous catalog. The page
reports pending activation, verified completion, verified recovery, or recovery
requiring administrator attention. Eligible reload normalization is recorded
with the operator identity. An interrupted activation blocks further mutations;
the journal is a diagnostic safeguard, not automatic crash recovery.

Cloud performs the whole transaction outside the Wicket request and additionally
requires configured consumer checks. Set `GEOSERVER_GITCONFIG_VERIFY_WMS_URLS`
and/or `GEOSERVER_GITCONFIG_VERIFY_REST_URLS`, plus optional verification username
and password, in the external environment. See
[Cloud operations](docs/GEOSERVER-CLOUD.md#operations) for endpoint constraints,
verification bounds and recovery behavior. Maintenance isolation remains required.

For branch integration builds, install both companion libraries and use
`mvn -Djgit-config.version=0.3.0-SNAPSHOT clean verify` to consume their current
development artifacts rather than older released libraries.

CI pins compatible companion source commits in `.github/workflows/ci.yml`
(`JGIT_CONFIG_REF` and `JGIT_CONFIG_WICKET_REF`) and installs their original
snapshot versions in dependency order. Update these pins together when adopting
new companion APIs; default branches or older release tags may be incompatible.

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
Java 17 and Maven are required. Compile against GeoServer 3.0.2 provided APIs;
release acceptance uses vanilla 3.0.3 and Cloud 3.1.0-SNAPSHOT. The host must
provide Wicket 10.12+ and Jakarta Servlet; the old vanilla 3.0.2 image's Wicket
10.11.0 has known advisories. Install `dev.geoverse:jgit-config:0.3.0-SNAPSHOT`
and `jgit-config-wicket:0.3.0-SNAPSHOT` locally, core first, then run `mvn clean verify`.
Override `-Dgeoserver.version=...` only after checking the full host stack.
Stop GeoServer, back up its Data Directory, inspect the plugin ZIP for duplicate
dependencies, replace plugin JARs as a set, restart and find **Configuration History**
in the server menu. See [release operations](docs/RELEASE.md).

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
Default read-only; initialization and writes require `-Dgeoserver.gitconfig.maintenance=true` **and** external isolation of all other writers and requests. This flag is an operator assertion, not a lock. Use a disposable instance first. Remote synchronization requires explicit environment configuration as described above; raw diff/file content remains disabled. The strict initial policy rejects credential-like content (including encrypted passwords), and unfamiliar file types. Move geographic data outside the data directory. Do not use production until the acceptance tests in docs pass.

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
directory, logs, or repository history. Optional remote synchronization obtains
credentials from the process environment and passes them to the
Git client only in memory. The file in
[`examples/gitconfig.properties.example`](examples/gitconfig.properties.example)
contains deployment-tool placeholders, not secrets; do not copy resolved values
into a versioned directory. Local `gitconfig.properties`, `.env` and
`*.local.properties` files are ignored defensively.

This software is provided "as is", without warranties or guarantees, subject to the terms of the Apache License 2.0. Users are responsible for evaluating its suitability, security, configuration, deployment, and regulatory compliance.

This software is not designed, tested, or certified for safety-critical or mission-critical applications.

To the extent permitted by applicable law, the authors and maintainers assume no liability for damages resulting from the use, misuse, modification, or integration of this software into other systems.
