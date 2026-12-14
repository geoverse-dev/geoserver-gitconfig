# Changelog

## 0.2.0 — 2026-12-14

- Add an installable GeoServer Cloud adapter for the shared Data Directory
  backend while preserving the vanilla extension bundle.
- Propagate catalog restores through GeoServer Cloud's standard `ReloadEvent`
  and Spring Cloud Bus so catalog-consuming services converge through RabbitMQ.
- Fail startup when GitConfig is combined with `pgconfig`, an unsupported or
  ambiguous backend, or an explicitly disabled distributed event bus.
- Add Cloud unit, coverage, packaging, smoke, distributed restore and negative
  startup tests, including REST and WMS verification after restore.
- Keep restore reload asynchronous in the Cloud Web UI to avoid contending with
  Wicket configuration locks.
- Document installation, maintenance isolation, consistency and supported
  deployment boundaries.

## 0.1.0 — 2026-12-02

- Initial installable GeoServer vanilla Catalog History extension.
