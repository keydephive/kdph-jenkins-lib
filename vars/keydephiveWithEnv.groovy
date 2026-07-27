/**
 * Inject KeyDepHive secrets into a deploy command (OIDC preferred).
 *
 * Preferred: Jenkins OpenID Connect id-token credential → short-lived grant → ci run.
 * Fallback: long-lived kdph_ API key (logged as WARNING) — only when the OIDC
 * credential is missing, not when exchange/deploy fails.
 *
 * Usage:
 *   @Library('keydephive') _
 *   keydephiveWithEnv(org: 'acme', project: 'payments', env: 'prod') {
 *     // optional steps after the wrapped deploy command
 *   }
 *
 * Or with an explicit command:
 *   keydephiveWithEnv(org: 'acme', project: 'payments', env: 'prod', command: './deploy.sh')
 */
def call(Map args = [:], Closure body = null) {
  def org = required(args, 'org')
  def project = required(args, 'project')
  def envName = args.env ?: args.envName ?: 'staging'
  def apiUrl = args.apiUrl ?: env.KEYDEPHIVE_API_URL
  def command = args.command ?: './deploy.sh'
  def oidcCredId = args.oidcCredentialsId ?: 'keydephive-oidc'
  def apiKeyCredId = args.credentialsId ?: 'keydephive-token'
  def preferOidc = args.containsKey('preferOidc') ? !!args.preferOidc : true
  def audience = args.audience ?: 'keydephive'

  if (!apiUrl) {
    error 'KEYDEPHIVE_API_URL must be set (env or apiUrl: argument)'
  }

  def ranOidc = false

  if (preferOidc) {
    try {
      withCredentials([string(credentialsId: oidcCredId, variable: 'KEYDEPHIVE_OIDC_TOKEN')]) {
        ranOidc = true
        echo "KeyDepHive: exchanging OIDC JWT (credential ${oidcCredId}) for short-lived grant"
        withEnv([
          "KEYDEPHIVE_API_URL=${apiUrl}",
          "KEYDEPHIVE_OIDC_AUDIENCE=${audience}",
        ]) {
          sh """
            set -euo pipefail
            keydephive ci run \\
              --org '${escapeShell(org)}' \\
              --project '${escapeShell(project)}' \\
              --env '${escapeShell(envName)}' \\
              --oidc-token "\$KEYDEPHIVE_OIDC_TOKEN" \\
              -- ${command}
          """
        }
        if (body != null) {
          body()
        }
        return
      }
    } catch (err) {
      // Only fall back when the OIDC credential itself is missing.
      // Deploy/exchange failures must fail the build (do not mask with API key).
      if (ranOidc) {
        throw err
      }
      echo "KeyDepHive: OIDC credential '${oidcCredId}' unavailable (${err.getMessage()}). Falling back to API key if configured."
    }
  }

  withCredentials([string(credentialsId: apiKeyCredId, variable: 'KEYDEPHIVE_TOKEN')]) {
    echo 'WARNING: KeyDepHive using long-lived API key — prefer OIDC (credential keydephive-oidc)'
    withEnv(["KEYDEPHIVE_API_URL=${apiUrl}"]) {
      sh """
        set -euo pipefail
        keydephive ci run \\
          --org '${escapeShell(org)}' \\
          --project '${escapeShell(project)}' \\
          --env '${escapeShell(envName)}' \\
          --token "\$KEYDEPHIVE_TOKEN" \\
          -- ${command}
      """
    }
  }

  if (body != null) {
    body()
  }
}

private String required(Map args, String key) {
  def v = args[key]
  if (!v) {
    error "keydephiveWithEnv: missing required argument '${key}'"
  }
  return v.toString()
}

private String escapeShell(String s) {
  return s.replace("'", "'\\''")
}
