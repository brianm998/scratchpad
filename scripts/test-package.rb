# Exercise the workflow's Bash with fixture installers, without invoking Gradle.
require 'fileutils'
require 'json'
require 'open3'
require 'tmpdir'
require 'yaml'

Dir.chdir(File.expand_path('..', __dir__))
job = YAML.load_file('.github/workflows/package.yml').fetch('jobs').fetch('package')
steps = job.fetch('steps')
package = steps.find { |step| step['id'] == 'package' }.fetch('run')
verify = steps.find { |step| step.dig('env', 'EXPECTED_ARCH') }.fetch('run')
targets = {
  'macos-26' => ['macos-arm64.dmg', 'arm64'],
  'macos-26-intel' => ['macos-x64.dmg', 'x86_64'],
  'windows-2025' => ['windows-x64.msi', nil],
  'ubuntu-24.04' => ['linux-x64.deb', nil]
}

# A reusable workflow's matrix is one expression that picks between two literal
# lists with the apple_silicon input. Both lists must be JSON, and the false one
# must be the true one without the Apple silicon row; no `exclude` or job-level
# `if` may decide it instead.
def matrix_lists(file, key)
  line = File.readlines(file).find { |l| l.include?("#{key}: ${{ fromJSON(") }
  raise "#{file}: #{key} must be built with fromJSON" unless line
  lists = line.match(/fromJSON\(inputs\.apple_silicon && '([^']*)' \|\| '([^']*)'\)\s*\}\}\s*$/)
  raise "#{file}: #{key} must pick its lists with inputs.apple_silicon" unless lists
  raise "#{file}: #{key} must not use exclude" if line.include?('exclude')
  lists.captures.map { |list| JSON.parse(list) }
end

def apple_silicon_input(file)
  inputs = YAML.load_file(file)[true].fetch('workflow_call').fetch('inputs').fetch('apple_silicon')
  raise "#{file}: apple_silicon must default to true" unless inputs['type'] == 'boolean' && inputs['default'] == true
end

%w[.github/workflows/test.yml .github/workflows/package.yml].each { |file| apple_silicon_input(file) }

systems, without_mac = matrix_lists('.github/workflows/test.yml', 'os')
raise 'Wrong test matrix' unless systems == ['macos-latest', 'ubuntu-latest', 'windows-latest']
raise 'Only the Mac row may go without apple_silicon' \
  unless without_mac == ['ubuntu-latest', 'windows-latest']

rows, rows_without_mac = matrix_lists('.github/workflows/package.yml', 'include')
expected_rows = [
  { 'runner' => 'macos-26', 'target' => 'macos-arm64', 'format' => 'dmg', 'arch' => 'arm64' },
  { 'runner' => 'macos-26-intel', 'target' => 'macos-x64', 'format' => 'dmg', 'arch' => 'x86_64' },
  { 'runner' => 'windows-2025', 'target' => 'windows-x64', 'format' => 'msi' },
  { 'runner' => 'ubuntu-24.04', 'target' => 'linux-x64', 'format' => 'deb' }
]
raise 'Wrong package matrix' unless rows == expected_rows
raise 'Only the arm64 row may go without apple_silicon' \
  unless rows_without_mac == expected_rows.reject { |row| row['target'] == 'macos-arm64' }

rows.each do |row|
  suffix, arch = targets.delete(row.fetch('runner')) || raise('Unexpected runner')
  raise 'Wrong architecture' unless row['arch'] == arch
  ['', '1.0.0', '2.3.4'].each do |version|
    Dir.mktmpdir do |dir|
      env = { 'VERSION' => version, 'TARGET' => row.fetch('target'),
              'FORMAT' => row.fetch('format'), 'GITHUB_OUTPUT' => 'output' }
      File.write("#{dir}/gradle.properties", "scratchpad.version=1.2.3\r\n")
      File.write("#{dir}/gradlew", <<~'SH')
        #!/bin/bash
        set -e
        echo "$@" > args
        dest="desktopApp/build/compose/binaries/main/$FORMAT"
        mkdir -p "$dest"
        touch "$dest/original.$FORMAT"
      SH
      FileUtils.chmod(0755, "#{dir}/gradlew")
      raise 'Packaging failed' unless system(env, 'bash', '-eo', 'pipefail', '-c', package, chdir: dir)
      args = [':desktopApp:packageDistributionForCurrentOS']
      args << "-Pscratchpad.version=#{version}" unless version.empty?
      raise 'Wrong Gradle arguments' unless File.read("#{dir}/args").strip == args.join(' ')
      name = "ScratchPad-#{version.empty? ? '1.2.3' : version}-#{suffix}"
      raise 'Wrong installer' unless File.file?("#{dir}/#{name}") && File.read("#{dir}/output").strip == "installer=#{name}"
    end
  end
  next unless arch
  %w[arm64 x86_64].each do |actual|
    ok = system({ 'EXPECTED_ARCH' => arch }, 'bash', '-ec', "lipo() { echo #{actual}; }\n#{verify}")
    raise 'Architecture check failed' unless ok == (actual == arch)
  end
end
raise 'Missing runners' unless targets.empty?

# The license is compared in the installed app, on every system: no workflow
# step may look for it under the build folder, and each smoke script must run
# check_license before it starts the app.
steps.each do |step|
  body = step['run'].to_s
  raise 'package.yml still checks the build folder for LICENSE' \
    if body.include?('binaries/main/app') && body.include?('LICENSE')
end
%w[smoke-linux smoke-windows smoke-macos].each do |name|
  text = File.read("scripts/ci/#{name}.sh")
  checked = text.index('check_license')
  started = text.index('smoke_start_and_check')
  raise "#{name} must check the license before starting the app" \
    unless checked && started && checked < started
end

# The package's postinst calls xdg-desktop-menu, which needs a writable system
# menu directory; the headless runner has none, so smoke-linux.sh must create
# it before installing the .deb.
linux = File.read('scripts/ci/smoke-linux.sh')
mkdir = linux.index('/usr/share/desktop-directories')
install = linux.index('apt-get install')
raise 'smoke-linux.sh must create /usr/share/desktop-directories before installing' \
  unless mkdir && install && mkdir < install

# Exercise check_license on fixture folders without opening a window.
Dir.mktmpdir do |dir|
  check = lambda do |folder|
    env = { 'GITHUB_ACTIONS' => 'true', 'FOLDER' => folder }
    _, error, status = Open3.capture3(env, 'bash', '-c',
                                      'source scripts/ci/smoke-common.sh && check_license "$FOLDER"')
    [status.success?, error]
  end
  install_license = lambda do |folder|
    FileUtils.mkdir_p("#{folder}/lib/app/resources")
    FileUtils.cp('LICENSE', "#{folder}/lib/app/resources/LICENSE")
  end

  good = "#{dir}/app"
  install_license.call(good)
  ok, error = check.call(good)
  raise "Matching license rejected: #{error}" unless ok

  spaced = "#{dir}/app folder with space"
  install_license.call(spaced)
  ok, error = check.call(spaced)
  raise "Matching license rejected for a spaced folder: #{error}" unless ok

  FileUtils.mkdir_p("#{dir}/empty")
  ok, error = check.call("#{dir}/empty")
  raise 'Missing license accepted' if ok
  raise 'Missing-license error lacks detail' \
    unless error.include?('error:') && error.include?("#{dir}/empty")

  changed = "#{dir}/changed"
  install_license.call(changed)
  File.open("#{changed}/lib/app/resources/LICENSE", 'ab') { |f| f.write("\nextra\n") }
  ok, error = check.call(changed)
  raise 'Changed license accepted' if ok
  raise 'Changed-license error lacks detail' \
    unless error.include?('error:') && error.include?(changed)
end

# The secrets job's script must name every missing value before any build
# starts, in the wording of the two signing scripts, and must never echo a value.
secrets_script = 'scripts/ci/check-release-secrets.sh'
secret_names = %w[MACOS_CERTIFICATE_P12 MACOS_CERTIFICATE_PASSWORD APPLE_ID APPLE_APP_PASSWORD]
variable_names = %w[APPLE_TEAM_ID]
all_names = secret_names + variable_names
sentinel = lambda { |name| "sentinel-value-for-#{name}" }
check_secrets = lambda do |overrides|
  env = all_names.to_h { |name| [name, sentinel.call(name)] }.merge(overrides)
  out, err, status = Open3.capture3(env, 'bash', secrets_script)
  leaked = all_names.any? { |name| env.fetch(name).length > 8 && (out + err).include?(env.fetch(name)) }
  raise 'check-release-secrets.sh echoed a value' if leaked
  [status.success?, out, err]
end

ok, out, err = check_secrets.call({})
raise 'Complete environment rejected' unless ok
raise 'Complete environment printed something' unless out.empty? && err.empty?

empty = all_names.to_h { |name| [name, ''] }
ok, out, err = check_secrets.call(empty)
raise 'Empty environment accepted' if ok
raise 'Empty environment printed something' unless out.empty?
secret_names.each do |name|
  raise "Empty environment did not name #{name}" unless err.include?("Missing release secret #{name}\n")
end
variable_names.each do |name|
  raise "Empty environment did not name #{name}" unless err.include?("Missing release variable #{name}\n")
end
raise 'Empty environment error is not only the missing names' \
  unless err.lines.map(&:chomp).sort == (secret_names.map { |n| "Missing release secret #{n}" } +
                                        variable_names.map { |n| "Missing release variable #{n}" }).sort

all_names.each do |name|
  ok, _out, err = check_secrets.call(name => '')
  expected = secret_names.include?(name) ? "Missing release secret #{name}" : "Missing release variable #{name}"
  raise "Single missing #{name} not reported" if ok || !err.include?(expected)
  raise "Single missing #{name} reported more than itself" unless err.lines.map(&:chomp) == [expected]
end

# Exercise release validation and the actual publish step without a token or network.
# A tag or a dispatch may carry a build number after the version; the script
# then prints two lines, the version and the build, and one line only without.
require 'digest'
def validate(event, value, expected, build = nil)
  env = { 'GITHUB_EVENT_NAME' => event, 'GITHUB_REF_NAME' => value, 'VERSION' => value }
  env['BUILD'] = build if build
  output, error, status = Open3.capture3(env, 'bash', 'scripts/release-version.sh')
  if expected
    lines = output.lines.map(&:chomp)
    raise "Wrong version for #{value}" unless status.success? && lines == [expected, build].compact
  else
    raise "Expected version error for #{value}" \
      unless !status.success? && error.include?('vX.Y.Z') && error.include?(value)
  end
end

validate('workflow_dispatch', '1.0.0', '1.0.0')
validate('workflow_dispatch', '1.0.0', '1.0.0', '7')
validate('workflow_dispatch', 'v1.0.0', nil)
validate('workflow_dispatch', '1.2.3', nil, '0')
validate('push', 'v1.0.0', '1.0.0')
validate('push', 'v255.255.65535', '255.255.65535')
validate('push', 'v1.2.3-4', '1.2.3', '4')
validate('push', 'v1.0.0-2', '1.0.0', '2')
validate('push', 'v255.255.65535-9', '255.255.65535', '9')
%w[v1.0 v0.9.0 v1.0.0-rc1 v256.0.0 v1.256.0 v1.0.65536 v1.00.0 1.0.0 v1.0.18446744073709551616
   v1.2.3-0 v1.2.3-04 v01.2.3-4 v256.1.2-4 v1.2.65536-4 v1.2.3- v1.2.3-4-5].each do |tag|
  validate('push', tag, nil)
end

# The dispatch inputs and the check job's outputs are what the sibling release
# tasks read: version, build and the dry-run flag.
release = YAML.load_file('.github/workflows/release.yml').fetch('jobs')
inputs = YAML.load_file('.github/workflows/release.yml')[true].fetch('workflow_dispatch').fetch('inputs')
raise 'Version input must stay required' unless inputs.dig('version', 'type') == 'string' && inputs['version']['required'] == true
raise 'Build input must be an optional string' \
  unless inputs.dig('build', 'type') == 'string' && !inputs.dig('build', 'required')
raise 'Dry-run input must default to true' \
  unless inputs.dig('dry_run', 'type') == 'boolean' && inputs.dig('dry_run', 'default') == true
check_outputs = release.dig('check', 'outputs')
raise 'check must pass the version through' unless check_outputs['version'] == '${{ steps.validate.outputs.version }}'
raise 'check must pass the build through' unless check_outputs['build'] == '${{ steps.validate.outputs.build }}'
gate = release.fetch('publish').fetch('steps').first.fetch('run')
raise 'Publish must stay push-only' unless gate.include?('github.event_name') && gate.include?('push')

publish = release.fetch('publish').fetch('steps').last.fetch('run')
installers = %w[macos-arm64.dmg macos-x64.dmg windows-x64.msi linux-x64.deb].map { |s| "ScratchPad-1.0.0-#{s}" }
sha = 'a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2'
Dir.mktmpdir do |dir|
  stub = <<~'SH'
    gh() {
      if [[ $1 == api ]]; then
        [[ $RELEASES != error ]] || return 1
        echo "$RELEASES"
      else
        echo "$@" >> calls
      fi
    }
  SH
  run = lambda do |releases, command, tag = 'v1.0.0', version = '1.0.0'|
    env = { 'TAG' => tag, 'VERSION' => version, 'RELEASES' => releases, 'SHA' => sha }
    File.write("#{dir}/calls", '')
    _, error, status = Open3.capture3(env, 'bash', '-eo', 'pipefail', '-c', stub + publish, chdir: dir)
    expected = command ? "#{command} #{installers.join(' ')} SHA256SUMS.txt\n" : ''
    raise "Unexpected release action: #{error}" unless status.success? == !!command && File.read("#{dir}/calls") == expected
  end
  installers.each { |name| File.write("#{dir}/#{name}", name) }
  raise 'Publish must name the installers from the version output' \
    unless release.dig('publish', 'steps').last.dig('env', 'VERSION') == '${{ needs.check.outputs.version }}'
  # A reused tag must not latch onto a stale result: only a draft whose
  # target_commitish is the built sha is refreshed; every other match refuses.
  run.call('[]', "release create v1.0.0 --draft --verify-tag --generate-notes --target #{sha}")
  # A build-tagged release (v{version}-{build}) attaches version-only names, so
  # the tag's build suffix never reaches a filename.
  run.call('[]', "release create v1.0.0-2 --draft --verify-tag --generate-notes --target #{sha}", 'v1.0.0-2', '1.0.0')
  sums = installers.map { |name| "#{Digest::SHA256.hexdigest(name)}  #{name}\n" }.join
  raise 'Wrong checksums' unless File.read("#{dir}/SHA256SUMS.txt") == sums
  run.call(%([{"tag_name":"v2.0.0","draft":false}]\n[{"tag_name":"v1.0.0","draft":true,"target_commitish":"#{sha}"}]),
           'release upload v1.0.0 --clobber')
  run.call(%([{"tag_name":"v1.0.0","draft":true,"target_commitish":"0000000000000000000000000000000000000000"}]), nil)
  run.call('[{"tag_name":"v1.0.0","draft":true}]', nil)
  run.call('[{"tag_name":"v1.0.0","draft":false}]', nil)
  run.call('error', nil)
  File.delete("#{dir}/#{installers.last}")
  run.call('[]', nil)
end

# Every run of the workflow prints the same five step markers, so MASON can
# follow a run: release.yml prints secrets, version and upload; the shared
# test and package jobs print their own, CI runs included.
{
  '.github/workflows/release.yml' => %w[secrets version upload],
  '.github/workflows/test.yml' => %w[test],
  '.github/workflows/package.yml' => %w[package]
}.each do |file, names|
  text = File.read(file)
  names.each do |name|
    raise "#{file} must emit ::release-step #{name}" unless text.include?("::release-step #{name} ")
  end
end
raise 'Release must print the upload skip marker' \
  unless File.read('.github/workflows/release.yml').include?('::release-step upload skip ')

# CI leaves the Apple silicon machines to releases, where MASON's Macs do not
# run: both of its callers pass apple_silicon false, Release passes neither.
ci_jobs = YAML.load_file('.github/workflows/ci.yml').fetch('jobs')
%w[test package].each do |name|
  raise "CI must skip Apple silicon in #{name}" unless ci_jobs.dig(name, 'with', 'apple_silicon') == false
end
raise 'Release must test on Apple silicon' if release.dig('test', 'with')
raise 'Release must package on Apple silicon' if release.dig('package', 'with', 'apple_silicon')

# Signing is opt-in only for Release, including its manual dry run.
ci = ci_jobs.fetch('package')
raise 'CI must not sign' if ci['secrets'] || ci.dig('with', 'sign')
raise 'Release must sign' unless release.dig('package', 'with', 'sign') == true
secrets = %w[MACOS_CERTIFICATE_P12 MACOS_CERTIFICATE_PASSWORD APPLE_ID APPLE_APP_PASSWORD]
raise 'Unexpected release secrets' unless release.dig('package', 'secrets').keys.sort == secrets.sort
steps.each do |step|
  next unless step.fetch('env', {}).values.any? { |v| v.include?('secrets.') }
  raise 'Unguarded signing credentials' unless step['if'] == "runner.os == 'macOS' && inputs.sign"
end

# Substitute Apple's tools, including a rejection returned with exit code zero.
Dir.mktmpdir do |dir|
  env = { 'RUNNER_TEMP' => dir, 'GITHUB_OUTPUT' => "#{dir}/output", 'APPLE_TEAM_ID' => 'TEAM',
          'MACOS_CERTIFICATE_P12' => 'cDEy', 'MACOS_CERTIFICATE_PASSWORD' => 'fixture-password',
          'APPLE_ID' => 'fixture@example.com', 'APPLE_APP_PASSWORD' => 'fixture-token' }
  stub = <<~'SH'
    security() {
      if [[ $1 == find-identity ]]; then
        echo '1) ABC "Developer ID Application: Example (TEAM)"'
      fi
    }
    base64() { cat >/dev/null; }
    xcrun() {
      echo "$1 $2" >> "$RUNNER_TEMP/calls"
      case "$2" in
        submit) printf '{"id":"123","status":"%s"}\n' "$VERDICT" ;;
        log) echo '{"issues":["bad signature"]}' ;;
        validate) [[ $VERDICT == Accepted ]] ;;
        staple) return 0 ;;
        *) return 1 ;;
      esac
    }
  SH
  run = lambda do |script, overrides|
    out, err, status = Open3.capture3(env.merge(overrides), 'bash', '-c', stub + "source scripts/ci/#{script}.sh fixture.dmg")
    raise 'Leaked secret' if secrets.any? { |key| (out + err).include?(env.fetch(key)) }
    [status.success?, err]
  end
  cert = 'import-macos-certificate'
  notary = 'notarize-macos'
  (secrets + ['APPLE_TEAM_ID']).each do |key|
    ok, err = run.call(key.start_with?('MACOS') ? cert : notary, key => '')
    raise "Expected missing #{key}" if ok || !err.include?(key)
  end
  ok, = run.call(cert, 'APPLE_TEAM_ID' => 'OTHER')
  raise 'Wrong team accepted' if ok
  ok, err = run.call(cert, {})
  raise "Identity selection failed: #{err}" unless ok && File.readlines(env['GITHUB_OUTPUT']).first == "identity=Example (TEAM)\n"
  ok, err = run.call(notary, 'VERDICT' => 'Invalid')
  raise 'Missing Apple diagnostics' if ok || !err.include?('bad signature')
  ok, err = run.call(notary, 'VERDICT' => 'Accepted')
  raise "Notarization failed: #{err}" unless ok
  expected = ['notarytool submit', 'notarytool log', 'notarytool submit', 'stapler staple', 'stapler validate']
  raise 'Wrong notarization sequence' unless File.readlines("#{dir}/calls").map(&:strip) == expected
end
