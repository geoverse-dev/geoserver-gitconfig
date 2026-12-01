# Privacy

GeoServer GitConfig versions the active GeoServer Data Directory in a local Git repository. It stores eligible GeoServer configuration files, Git history, commit messages, administrator names, generated administrator email addresses, branches, tags, and repository settings. Its authenticated Web UI reads repository status and periodically performs a same-origin request to update the catalog-status indicator.

The extension does not include telemetry, analytics, advertising, or automatic reporting to the maintainers. The initial GeoServer integration disables remote Git operations. The underlying libraries can communicate with configured Git remotes only if a host explicitly enables and invokes those operations.

GeoServer configuration files, Git history, commit metadata, Wicket session state, and any future remote repository may contain personal data, credentials, connection details, or other sensitive information. Removing a file from the current catalog does not remove earlier copies from Git history.

Operators are responsible for access control, repository security, backups, retention, deletion, review of configuration content, and operation under applicable data-protection laws, including the GDPR where applicable. This project does not represent that a deployment is compliant with any regulation.
