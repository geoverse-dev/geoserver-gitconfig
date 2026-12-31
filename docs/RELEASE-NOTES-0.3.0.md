# GeoServer GitConfig 0.3.0 — candidate notes

The candidate adds optional, explicitly configured HTTPS backup synchronization,
verified activation/recovery and safer catalog review. Local Data Directory
operation remains the default. Saving does not publish or activate changes.

- Explicit authenticated fetch, publish and fast-forward-only update; no force
  push, automatic push or browser-supplied credentials.
- Complete candidate content validation and catalog reference checks before
  saving; saved references checked before publication/export, including history.
  Active candidate identities/bindings are checked against GeoServer APIs.
- Bounded, escaped textual previews and comparison; separate warnings/blockers;
  binary/protected content excluded and raw historical access still disabled.
- Revalidated ZIP downloads and structured, bounded local operation auditing.
- Revision, pending, observed remote and activation/recovery state in the global
  indicator. Ajax navigation/comparison preserve current selection.
- Synchronous verification within activation; whole transactions queued outside
  Wicket requests in Cloud; configured WMS/REST consumer checks and compensation.
- Coordinated 0.3.0 artifacts, SBOMs/checksums and reproducible acceptance fixtures.

Upgrade the companion libraries and extension together. Wicket 10.12+ must be
provided by the host; the release vanilla fixture uses GeoServer 3.0.3, replacing
the older 3.0.2 runtime. The API compilation baseline remains 3.0.2. Configuration
and deployment requirements, limits and rollback are in [RELEASE.md](RELEASE.md).

Known boundaries remain: one writer, externally isolated maintenance, shared
Cloud datadir only, no pgconfig or online/multi-writer guarantees. Validation does
not test all service semantics/data connectivity. No distributed atomicity or
automatic crash recovery. Audit failure requires state review before retry.
