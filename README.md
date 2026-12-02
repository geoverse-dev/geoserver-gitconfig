# GeoServer GitConfig

A native GeoServer vanilla Web UI extension for saving and recovering catalog configurations. Git is an internal implementation detail: the main **Configuration History** page uses catalog-oriented language for pending changes, saved versions and restoration, while technical operations remain under **Advanced diagnostics**. It embeds `jgit-config-wicket` and uses `jgit-config` directly. No standalone server, REST API or duplicated Git logic.

## Build
Java 17, Maven, GeoServer 3.0.2 baseline. The matching host stack includes Wicket 10.11.0 and Jakarta Servlet. Install `dev.geoverse:jgit-config:0.1.0-SNAPSHOT` and `jgit-config-wicket:0.1.0-SNAPSHOT` locally (`mvn clean install` in each, core first). Then run `mvn clean verify`. Override `-Dgeoserver.version=...` only after checking Wicket, Jakarta Servlet, Spring and security compatibility. The plugin ZIP is in `target/`. Stop GeoServer, back up its data directory, inspect the ZIP for duplicate dependency versions, unpack JARs into `WEB-INF/lib`, restart. Find **Configuration History** in the server menu.

The build enforces at least 85% line and branch coverage with JaCoCo. Repository-local
commands are available through `make test`, `make coverage`, `make verify`, and
`make clean`. The HTML report is generated at `target/site/jacoco/index.html`.

## Safety
Default read-only; initialization and writes require `-Dgeoserver.gitconfig.maintenance=true` **and** external isolation of all other writers and requests. This flag is an operator assertion, not a lock. Use a disposable instance first. Remote operations and raw diff/file content are disabled pending security hardening. The strict initial policy rejects credential-like content (including encrypted passwords), and unfamiliar file types. Move geographic data outside the data directory. Do not use production until the acceptance tests in docs pass.

This is source kickoff, not a validated binary release. See docs/SPECIFICATION.md and docs/SECURITY.md.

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
