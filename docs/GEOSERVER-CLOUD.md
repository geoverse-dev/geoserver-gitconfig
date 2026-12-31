# GeoServer Cloud installation

GeoServer GitConfig supports GeoServer Cloud only with the shared
data-directory catalog backend. The PostgreSQL `pgconfig` backend is
intentionally incompatible because its catalog state is not represented by the
filesystem data directory.

## Build

Install matching `jgit-config` and `jgit-config-wicket` artifacts, then run:

```bash
make cloud-verify
```

The installable bundle is generated as:

```text
cloud/target/geoserver-gitconfig-cloud-<version>-cloud.zip
```

The adapter currently targets the GeoServer Cloud 3.1 development baseline
(Spring Boot 4.2, Spring Framework 7.1, Java 17 and Wicket 10.12). Runtime E2E
validation against a concrete image tag is required before each release.

## Activation

Unpack the Cloud ZIP into a directory mounted read-only at
`/opt/additional_libs` on the `webui` service. Do not install the Cloud adapter
in vanilla GeoServer.

Configure:

```yaml
geoserver:
  service:
    webui:
      enabled: true
  extension:
    gitconfig:
      enabled: true
  backend:
    data-directory:
      enabled: true
    pgconfig:
      enabled: false
  bus:
    enabled: true
spring:
  cloud:
    bus:
      enabled: true
```

The default for `geoserver.extension.gitconfig.enabled` is false. The adapter
does not activate on non-Web UI services.

## Fail-closed backend policy

When GitConfig is enabled:

- data directory enabled and pgconfig disabled: startup is allowed;
- pgconfig enabled: startup fails, even if data directory is also enabled;
- neither backend enabled: startup fails.
- either the GeoServer event bus or Spring Cloud Bus explicitly disabled:
  startup fails because distributed catalog reload cannot be guaranteed.

When GitConfig is disabled, the adapter registers no plugin beans and does not
interfere with either backend.

## Operations

Use a persistent shared data directory and a single Web UI writer. Mutable Git
operations require an isolated maintenance window: stop or block REST and other
catalog writers, create an external backup, perform the operation, then verify
catalog and WMS behavior. A JVM lock in the Web UI process is not a distributed
lock.

The adapter queues the entire activation transaction outside the Wicket request,
avoiding contention with Wicket's configuration locks. The page shows pending
work and polls for completion. Further GitConfig operations are blocked while
activation is pending. The worker rechecks the original repository, branch and
commit before changing the catalog. Fetch and publication remain separate;
remote credentials are closed before dispatching a fetched immutable commit.

Reload is synchronous inside the transaction. After reload, tracked catalog IDs,
names and layer resource/default-style bindings are checked locally. GeoServer
Cloud publishes its standard ReloadEvent through the bus. Configure internal
consumer checks through the process environment, normally loaded from an
external .env during setup:

```dotenv
GEOSERVER_GITCONFIG_VERIFY_WMS_URLS=http://wms:8080/wms
GEOSERVER_GITCONFIG_VERIFY_REST_URLS=http://restconfig:8080/rest
GEOSERVER_GITCONFIG_VERIFY_USERNAME=
GEOSERVER_GITCONFIG_VERIFY_PASSWORD=
```

At least one endpoint is required before activation. Lists are comma-separated,
with at most 16 endpoints each; URLs cannot contain user information, queries or
fragments. Optional Basic credentials belong only in the external environment.
Checks retry within a 30-second window with bounded requests and response sizes.
They inspect enabled layers: WMS capabilities must advertise the layer
and its default style; REST must report the expected default-style binding.
An empty catalog uses the corresponding capabilities/layers listing.

On failure, the previous filesystem tree is restored, reloaded and checked
again. The page reports verified recovery or a recovery requiring administrator
attention. Eligible normalization written by GeoServer during reload is recorded
with the operator identity. A journal under .git records phases and prevents
further mutations after interrupted/unverified recovery. It does not implement
automatic crash recovery. Keep maintenance isolation until the result and all
relevant consumers have been reviewed; checks are limited to the configured
endpoints and layer bindings, not distributed atomicity or complete semantic
validation. Large catalogs must also fit the bounded verification window.

Never put Git passwords, access tokens or private keys in the data directory,
GeoServer configuration, repository, image or Compose file. Inject credentials
from the environment or an external credential provider.

## Unsupported

- pgconfig;
- pod-local or divergent data directories;
- multiple concurrent GitConfig writers;
- restore without a working distributed event bus;
- automatic catalog migration between backends.
