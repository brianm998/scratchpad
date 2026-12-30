# Exercise the workflow's Bash with fixture installers, without invoking Gradle.
require 'fileutils'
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

job.fetch('strategy').fetch('matrix').fetch('include').each do |row|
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

# Exercise release validation and the actual publish step without a token or network.
require 'digest'
def validate(event, value, expected)
  env = { 'GITHUB_EVENT_NAME' => event, 'GITHUB_REF_NAME' => value, 'VERSION' => value }
  output, error, status = Open3.capture3(env, 'bash', 'scripts/release-version.sh')
  if expected
    raise "Wrong version for #{value}" unless status.success? && output.chomp == expected
  else
    raise "Expected version error for #{value}" if status.success? || !error.include?('vX.Y.Z')
  end
end

validate('workflow_dispatch', '1.0.0', '1.0.0')
validate('workflow_dispatch', 'v1.0.0', nil)
validate('push', 'v1.0.0', '1.0.0')
validate('push', 'v255.255.65535', '255.255.65535')
%w[v1.0 v0.9.0 v1.0.0-rc1 v256.0.0 v1.256.0 v1.0.65536 v1.00.0 1.0.0 v1.0.18446744073709551616].each do |tag|
  validate('push', tag, nil)
end

release = YAML.load_file('.github/workflows/release.yml').fetch('jobs')
publish = release.fetch('publish').fetch('steps').last.fetch('run')
installers = %w[macos-arm64.dmg macos-x64.dmg windows-x64.msi linux-x64.deb].map { |s| "ScratchPad-1.0.0-#{s}" }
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
  run = lambda do |releases, command|
    env = { 'TAG' => 'v1.0.0', 'RELEASES' => releases }
    File.write("#{dir}/calls", '')
    _, error, status = Open3.capture3(env, 'bash', '-eo', 'pipefail', '-c', stub + publish, chdir: dir)
    expected = command ? "#{command} #{installers.join(' ')} SHA256SUMS.txt\n" : ''
    raise "Unexpected release action: #{error}" unless status.success? == !!command && File.read("#{dir}/calls") == expected
  end
  installers.each { |name| File.write("#{dir}/#{name}", name) }
  run.call('[]', 'release create v1.0.0 --draft --verify-tag --generate-notes')
  sums = installers.map { |name| "#{Digest::SHA256.hexdigest(name)}  #{name}\n" }.join
  raise 'Wrong checksums' unless File.read("#{dir}/SHA256SUMS.txt") == sums
  run.call(%([{"tag_name":"v2.0.0","draft":false}]\n[{"tag_name":"v1.0.0","draft":true}]),
           'release upload v1.0.0 --clobber')
  run.call('[{"tag_name":"v1.0.0","draft":false}]', nil)
  run.call('error', nil)
  File.delete("#{dir}/#{installers.last}")
  run.call('[]', nil)
end

# Signing is opt-in only for Release, including its manual dry run.
ci = YAML.load_file('.github/workflows/ci.yml').fetch('jobs').fetch('package')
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
