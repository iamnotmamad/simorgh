# Security policy

## Reporting a vulnerability

Please report security issues **privately** via GitHub Security Advisories:
<https://github.com/iamnotmamad/simorgh/security/advisories/new>

Do not open a public issue for vulnerabilities, and never paste passwords,
keystore files, API keys, or other secrets into issues, pull requests, or commits.

## Secrets in this repository

This repository is public. Release signing material is intentionally **not** included:
`keystore.properties`, `*.keystore`, and `*.jks` are git-ignored. Only the placeholder
template `Android/src/app/keystore.properties.example` is tracked — it contains no
real credentials. If you ever find a real secret in this repo, treat it as compromised,
rotate it immediately, and report it as above.

## Supported versions

Only the latest release is supported with security fixes.
