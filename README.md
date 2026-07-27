# kdph-jenkins-lib

KeyDepHive Jenkins shared library — OIDC-first secret injection for customer pipelines.

Exchanges a short-lived Jenkins OIDC JWT for a KeyDepHive deploy grant, then runs
`keydephive ci run` so secrets never sit as long-lived `kdph_` credentials in Jenkins.

**Repository:** [github.com/keydephive/kdph-jenkins-lib](https://github.com/keydephive/kdph-jenkins-lib)

## Install (customer Jenkins)

1. Jenkins → **Manage Jenkins** → **System** → **Global Pipeline Libraries**
2. Add a library:
   - **Name:** `keydephive` (this is what `@Library('keydephive')` uses)
   - **Default version:** `v1.0.0` (or `main`)
   - **Modern SCM** → Git → `https://github.com/keydephive/kdph-jenkins-lib.git`
   - **Library path:** leave empty (library root is this repo)
3. Allow override of default version if teams need to pin tags.

Pipeline:

```groovy
@Library('keydephive@v1.0.0') _
```

## Prerequisites

| Requirement | Notes |
|-------------|--------|
| KeyDepHive CLI on agents | `keydephive` on `PATH` |
| `KEYDEPHIVE_API_URL` | Your KeyDepHive API base URL |
| OIDC trust in project → Deploy | Issuer = Jenkins OIDC issuer, audience `keydephive`, `sub` matcher for the job |
| Jenkins OIDC credential | OpenID Connect Provider plugin → id-token credential id `keydephive-oidc` |

### Jenkins OIDC setup (recommended)

1. Install **OpenID Connect Provider** (`oidc-provider`).
2. Create an **OpenID Connect id token** credential:
   - ID: `keydephive-oidc`
   - Audience: `keydephive`
3. In KeyDepHive → Project → Deploy → add **Jenkins** OIDC trust:
   - Issuer: your Jenkins OIDC issuer (often `https://<jenkins>/oidc`)
   - Audience: `keydephive`
   - Subject: match the job identity (e.g. `job:folder/deploy-prod` or a `*` prefix)

## Usage (OIDC — preferred)

```groovy
@Library('keydephive@v1.0.0') _

pipeline {
  agent any
  environment {
    KEYDEPHIVE_API_URL = 'https://api.example.com'
  }
  stages {
    stage('Deploy') {
      steps {
        keydephiveWithEnv(
          org: 'acme',
          project: 'payments-api',
          env: 'prod',
          command: './deploy.sh',
          oidcCredentialsId: 'keydephive-oidc',
        )
      }
    }
  }
}
```

## API key fallback (less secure)

If the OIDC credential is missing, the library falls back to credential id
`keydephive-token` (`kdph_…`) and logs a **WARNING**. Prefer fixing OIDC.

```groovy
keydephiveWithEnv(
  org: 'acme',
  project: 'payments-api',
  env: 'staging',
  preferOidc: false,
  credentialsId: 'keydephive-token',
  command: './deploy.sh',
)
```

## Audit trail

Successful OIDC deploys emit on the KeyDepHive side:

- `auth.oidc.exchange` — short-lived grant minted (issuer, sub, trust, env)
- `deploy.session.create` / `deploy.unwrap` — sealed session with `principal.kind=jenkins`

Revoke the OIDC trust (or tighten claim matchers) to cut off future builds without
rotating secrets in Jenkins.

## Branches

| Branch | Use |
|--------|-----|
| `dev` | Active development |
| `uat` | Pre-production / customer UAT |
| `main` | Stable (default) |

## Versioning

Tag releases from `main` as `vMAJOR.MINOR.PATCH`. Customers should pin a tag in `@Library('keydephive@v…')` (or `main` / `uat` / `dev` for rolling tracks).
