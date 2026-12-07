# Spec Delta

## ADDED Requirements

### Requirement: A published APK embeds its release notes

The release workflow SHALL embed the same bounded, validated structured-notes document in the signed APK that it uploads as the versioned release-notes asset. The embedded document SHALL match the APK's release tag and be readable from the installed package offline.

#### Scenario: Published release contains matching notes
- **WHEN** a stable app release is assembled and published
- **THEN** the signed APK contains the exact structured notes uploaded with that release
- **AND** the published checksum covers that final signed APK

#### Scenario: The embedded file is missing or mismatched
- **WHEN** the assembled APK lacks the validated notes or the embedded bytes differ from the release asset
- **THEN** the release fails validation before publication
