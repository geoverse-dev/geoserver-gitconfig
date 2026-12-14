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

The adapter schedules the Web UI catalog reload after the restore response has
completed, avoiding contention with Wicket's configuration locks. Requests can
observe a short eventual-consistency window while that local reload finishes.
GeoServer Cloud publishes its standard `ReloadEvent` through Spring Cloud Bus;
every catalog-consuming service receives it through the configured transport
(for example RabbitMQ) and reloads its local catalog. Bounded verification
retries are appropriate. If the bus is unavailable, treat the restore as
incomplete and keep the maintenance window closed until all services converge.

Never put Git passwords, access tokens or private keys in the data directory,
GeoServer configuration, repository, image or Compose file. Inject credentials
from the environment or an external credential provider.

## Unsupported

- pgconfig;
- pod-local or divergent data directories;
- multiple concurrent GitConfig writers;
- restore without a working distributed event bus;
- automatic catalog migration between backends.
