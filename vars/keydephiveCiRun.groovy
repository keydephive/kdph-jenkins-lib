/**
 * Thin alias for keydephiveWithEnv — runs a single command with sealed secrets.
 *
 *   keydephiveCiRun(org: 'acme', project: 'payments', env: 'prod', command: './deploy.sh')
 */
def call(Map args = [:]) {
  keydephiveWithEnv(args)
}
