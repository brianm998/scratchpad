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
  ['', '1.0.0', '2.3.4', '0.1.0', '1.0.0-rc.1+5'].each do |version|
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
# A dispatch may carry a build number after the version; the script then prints
# two lines, the version and the build, and one line only without. The tag a
# real build runs on is built here the same way (v{version}-{build}), and the
# check job compares it to the dispatched ref.
require 'digest'
def validate(version, build = nil)
  env = { 'VERSION' => version }
  env['BUILD'] = build if build
  Open3.capture3(env, 'bash', 'scripts/release-version.sh')
end

# Any semantic version passes unchanged (the examples of semver.org among them).
%w[0.1.0 0.0.0 0.0.4 1.0.0 1.2.3 10.20.30 255.255.65535 256.0.0 1.256.0 1.0.65536
   1.0.18446744073709551616 1.0.0-alpha 1.0.0-alpha.1 1.0.0-rc1 1.0.0-rc.1 1.0.0-0A.is.legal
   1.0.0-alpha0.valid 1.0.0--- 1.2.3----RC-SNAPSHOT.12.9.1--.12 1.2.3-4-5 1.0.0+5
   1.0.0+0.build.1-rc.10000aaa-kk-0.1 1.0.0-rc.1+build.1].each do |version|
  [nil, '1', '42'].each do |build|
    output, error, status = validate(version, build)
    raise "Wrong version for #{version} build #{build}: #{error}" \
      unless status.success? && output.lines.map(&:chomp) == [version, build].compact
  end
end
# Everything else is refused, and the message names the value.
['', '1', '1.2', '1.2.3.4', 'v1.2.3', '01.2.3', '1.02.3', '1.2.03', '1.2.3-', '1.2.3+', '1.2.3-01',
 '1.2.3-rc.01', '1.2.3-rc..1', '1.2.3-rc_1', '1.2.3+a+b', '1.2.3+a_b', '-1.2.3', ' 1.2.3', '1.2.3 ',
 "1.2.3\n4", "1.2.3\n", '1.2.3-é', '1.2.3;ls', '1.2.3/..', 'alpha'].each do |version|
  output, error, status = validate(version)
  raise "Expected version error for #{version.inspect}" \
    unless !status.success? && output.empty? && error.include?('semantic version') && error.include?(version)
end
%w[0 04 -1 4-5 1.0 x].each do |build|
  output, error, status = validate('1.2.3', build)
  raise "Expected build error for #{build}" \
    unless !status.success? && output.empty? && error.include?('build number') && error.include?(build)
end

# The dispatch inputs and the check job's outputs are what the sibling release
# tasks read: version, build and the dry-run flag.
release_text = File.read('.github/workflows/release.yml')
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

# workflow_dispatch is the only trigger: a pushed tag starts nothing, and MASON
# dispatches the workflow on the tag it cut
# (docs/decisions/4752-release-dispatch-only-trigger.md).
on_block = YAML.load_file('.github/workflows/release.yml')[true]
raise 'workflow_dispatch must be the only trigger' unless on_block.keys == ['workflow_dispatch']

publish_steps = release.fetch('publish').fetch('steps')
# The gate is the explicit stop: it wires the event, the ref type and the
# dry-run input into scripts/ci/release-gate.sh, which the fixtures below run.
gate = publish_steps.find { |step| step['id'] == 'gate' }
raise 'Publish must keep the gate' unless gate
raise 'Gate must see the event, the ref type and the dry-run input' \
  unless gate.dig('env', 'EVENT_NAME') == '${{ github.event_name }}' &&
         gate.dig('env', 'REF_TYPE') == '${{ github.ref_type }}' &&
         gate.dig('env', 'DRY_RUN') == '${{ inputs.dry_run }}' &&
         gate.fetch('run').include?('scripts/ci/release-gate.sh')

# The gate runs a file of the repository, so publish must check the repository
# out first: without actions/checkout the job starts in an empty workspace and
# every run failed at its first step with exit 127 (run 53210874516). The
# checkout is the first step and comes before the artifact download too,
# because checkout cleans the workspace and would delete the installers the
# download step brings in. It keeps no credentials: nothing in the job pushes.
checkout = publish_steps.find { |step| step['uses'].to_s.start_with?('actions/checkout') }
download_step = publish_steps.find { |step| step['uses'].to_s.start_with?('actions/download-artifact') }
raise 'Publish must check the repository out' unless checkout
raise 'Publish checkout must persist no credentials' \
  unless checkout.dig('with', 'persist-credentials') == false
raise 'The checkout must come before the gate' \
  unless publish_steps.index(checkout) < publish_steps.index(gate)
raise 'The checkout must come before the artifact download' \
  unless download_step && publish_steps.index(checkout) < publish_steps.index(download_step)

# The same mistake in any workflow: a job whose run step uses a file of the
# repository (scripts/…, ./gradlew, .mason/…) must have an actions/checkout
# step before it, or the file is not there on the runner. A job that only calls
# a reusable workflow has no steps of its own and is skipped.
repo_file = %r{scripts/|\./gradlew|\.mason/}
Dir['.github/workflows/*.yml'].sort.each do |file|
  YAML.load_file(file).fetch('jobs').each do |name, job|
    next unless job.is_a?(Hash) && job['steps'].is_a?(Array)
    checked_out_at = nil
    job['steps'].each_with_index do |step, index|
      checked_out_at = index if step['uses'].to_s.start_with?('actions/checkout')
      body = step['run'].to_s
      next if body.empty? || !body.match?(repo_file)
      raise "#{file}: job #{name} runs a repository file without an earlier " \
            'actions/checkout (the file would be missing on the runner)' \
        unless checked_out_at && checked_out_at < index
    end
  end
end

# MASON owns the draft and its notes (docs/decisions/4673): the workflow
# never passes a notes flag, and it never names the assets from the tag.
%w[--generate-notes --notes --notes-file --notes-from-tag].each do |flag|
  raise "release.yml must not pass #{flag}" if release_text.include?(flag)
end
raise 'release.yml must not name the assets from the tag' if release_text.include?('TAG#v')
# Nothing in any workflow makes a build public; publication stays with the owner.
Dir['.github/workflows/*.yml'].each do |file|
  raise "#{file} must not publish a release" if File.read(file).match?(/draft: false|make_latest|--latest/)
end
raise 'Top-level permissions must stay read' \
  unless YAML.load_file('.github/workflows/release.yml')['permissions'] == { 'contents' => 'read' }
raise 'Write access belongs to publish alone' \
  unless release.dig('publish', 'permissions', 'contents') == 'write' &&
         release.none? { |name, job| name != 'publish' && job.is_a?(Hash) && job.dig('permissions', 'contents') == 'write' }

sha = 'a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2'

# The check job is the gate before tests and packaging on a tag dispatch: the
# tagged commit must be on main, and the tag must be the one built from the
# version and build inputs. A dispatch on a branch (a dry run) skips both.
check_steps = release.dig('check', 'steps')
main_step = check_steps.find { |step| step['name'] == 'Require tagged commit on main' }
raise 'The main check must run on every tag ref' unless main_step && main_step['if'] == "github.ref_type == 'tag'"
validate_step = check_steps.find { |step| step['id'] == 'validate' }
raise 'validate must see the ref type and the ref name' \
  unless validate_step.dig('env', 'REF_TYPE') == '${{ github.ref_type }}' &&
         validate_step.dig('env', 'REF_NAME') == '${{ github.ref_name }}'
Dir.mktmpdir do |dir|
  # A real local git repository, no network: a commit origin/main contains
  # passes the ancestry check, a commit ahead of it fails.
  git = lambda do |*args|
    system('git', '-c', 'user.name=t', '-c', 'user.email=t@example.com', *args,
           chdir: dir, out: File::NULL, err: File::NULL)
  end
  git.call('init', '-q', '-b', 'main')
  git.call('commit', '-q', '--allow-empty', '-m', 'first')
  git.call('update-ref', 'refs/remotes/origin/main', 'HEAD')
  _out, error, status = Open3.capture3('bash', '-eo', 'pipefail', '-c', main_step.fetch('run'), chdir: dir)
  raise "A commit on main must pass the check: #{error}" unless status.success?
  git.call('commit', '-q', '--allow-empty', '-m', 'second')
  _out, _error, status = Open3.capture3('bash', '-eo', 'pipefail', '-c', main_step.fetch('run'), chdir: dir)
  raise 'A commit ahead of origin/main must fail the check' if status.success?

  # The validate step runs the version script and, on a tag ref, compares the
  # ref to the tag the inputs build.
  validate_output = "#{dir}/output"
  run_validate = lambda do |version, build, ref_type, ref_name|
    env = { 'VERSION' => version, 'REF_TYPE' => ref_type, 'REF_NAME' => ref_name,
            'GITHUB_SHA' => sha, 'GITHUB_OUTPUT' => validate_output }
    env['BUILD'] = build unless build.nil?
    File.write(validate_output, '')
    out, error, status = Open3.capture3(env, 'bash', '-eo', 'pipefail', '-c', validate_step.fetch('run'))
    [status, out, error, File.read(validate_output)]
  end
  status, out, error, written = run_validate.call('1.0.0', '3', 'tag', 'v1.0.0-3')
  raise "A dispatch on its own tag must pass: #{error}\n#{out}" unless status.success?
  raise 'Wrong check outputs' unless written == "version=1.0.0\nbuild=3\n"
  [['0.1.0', '1'], ['1.0.0-rc.1', '2']].each do |version, build|
    status, _out, error, written = run_validate.call(version, build, 'tag', "v#{version}-#{build}")
    raise "#{version} was refused: #{error}" \
      unless status.success? && written == "version=#{version}\nbuild=#{build}\n"
  end
  status, _out, error, written = run_validate.call('1.0.0', nil, 'branch', 'main')
  raise "A dry run on a branch must pass: #{error}" unless status.success?
  raise 'Wrong check outputs' unless written == "version=1.0.0\nbuild=\n"
  # A tag that is not the one built from the inputs fails the check: another
  # version, a build input the tag lacks, a tag suffix the inputs lack.
  [['v9.9.9-3', '1.0.0', '3'], ['v1.0.0', '1.0.0', '3'], ['v1.0.0-3', '1.0.0', nil]].each do |ref_name, version, build|
    status, out, error, _written = run_validate.call(version, build, 'tag', ref_name)
    raise "A #{ref_name} tag must fail the check: #{error}" if status.success?
    raise 'A mismatched tag must print the version fail marker' \
      unless out.include?('::release-step version fail')
  end
end

# The gate script is the stop itself: only MASON's dispatch on the tag it cut,
# with the dry-run input exactly false, prints start and sets run=true. A dry
# run (true, empty or any other value), a dispatch on a branch, a push and any
# unknown event or ref type print the skip marker and set run=false, so no
# create or upload can run.
Dir.mktmpdir do |dir|
  gate_output = "#{dir}/output"
  run_gate = lambda do |env|
    File.write(gate_output, '')
    out, error, status = Open3.capture3({ 'GITHUB_OUTPUT' => gate_output }.merge(env),
                                         'bash', 'scripts/ci/release-gate.sh')
    raise "Gate script failed: #{error}" unless status.success?
    [out, File.read(gate_output)]
  end
  out, written = run_gate.call('EVENT_NAME' => 'workflow_dispatch', 'REF_TYPE' => 'tag',
                               'DRY_RUN' => 'false', 'SHA' => sha)
  raise 'MASON dispatch on its tag must run the upload' \
    unless out.include?("::release-step upload start sha=#{sha}") && written == "run=true\n"
  [
    [{ 'EVENT_NAME' => 'workflow_dispatch', 'REF_TYPE' => 'tag', 'DRY_RUN' => 'true' }, 'dry-run'],
    [{ 'EVENT_NAME' => 'workflow_dispatch', 'REF_TYPE' => 'tag' }, 'dry-run'],
    [{ 'EVENT_NAME' => 'workflow_dispatch', 'REF_TYPE' => 'tag', 'DRY_RUN' => 'maybe' }, 'dry-run'],
    [{ 'EVENT_NAME' => 'workflow_dispatch', 'REF_TYPE' => 'branch', 'DRY_RUN' => 'false' },
     'event-workflow_dispatch-ref-branch'],
    [{ 'EVENT_NAME' => 'push', 'REF_TYPE' => 'tag', 'DRY_RUN' => 'false' }, 'event-push-ref-tag'],
    [{ 'REF_TYPE' => 'tag', 'DRY_RUN' => 'false' }, 'event-unknown-ref-tag']
  ].each do |env, reason|
    out, written = run_gate.call(env.merge('SHA' => sha))
    raise "A #{reason} must skip the upload" \
      unless out.include?("::release-step upload skip reason=#{reason}") && written == "run=false\n"
  end
end

attach_step = publish_steps.find { |step| step['id'] == 'attach' }
list_step = publish_steps.find { |step| step['id'] == 'list' }
gated = [download_step, attach_step, list_step].all? do |step|
  !step.nil? && step['if'].to_s.include?("steps.gate.outputs.run == 'true'")
end
raise 'Download, attach and list must all stay behind the gate' unless gated
raise 'Publish must name the installers from the version output' \
  unless attach_step.dig('env', 'VERSION') == '${{ needs.check.outputs.version }}'
attach = attach_step.fetch('run')
list = list_step.fetch('run')
installers = %w[macos-arm64.dmg macos-x64.dmg windows-x64.msi linux-x64.deb].map { |s| "ScratchPad-1.0.0-#{s}" }
# The gh stub answers the releases list from $RELEASES and the assets list
# from $ASSETS — but only at releases/<id>/assets for an id that is in
# $RELEASES, the one path GitHub serves, so a listing that asks for the assets
# under a tag fails here as it does on GitHub. It records every gh release
# call, and can fail the create or the upload on demand.
stub = <<~'SH'
  gh() {
    case $1 in
      api)
        case $3 in
          */releases)
            [[ ${RELEASES:-ok} != error ]] || return 1
            echo "$RELEASES"
            ;;
          */assets)
            [[ $3 == */releases/*/assets ]] || return 1
            id=${3#*/releases/}
            id=${id%%/*}
            echo "$RELEASES" |
              jq -sr -e --arg id "$id" '[.[][] | select((.id | tostring) == $id)] | length == 1' \
                >/dev/null || return 1
            [[ ${ASSETS:-ok} != error ]] || return 1
            echo "$ASSETS"
            ;;
          *) return 1 ;;
        esac
        ;;
      release)
        echo "$@" >> calls
        case $2 in
          create) [[ ${RELEASE_CREATE_FAIL:-} != 1 ]] ;;
          upload) [[ ${RELEASE_UPLOAD_FAIL:-} != 1 ]] ;;
          *) return 1 ;;
        esac
        ;;
      *) return 1 ;;
    esac
  }
SH
Dir.mktmpdir do |dir|
  installers.each { |name| File.write("#{dir}/#{name}", name) }
  files = installers + ['SHA256SUMS.txt']
  sums = installers.map { |name| "#{Digest::SHA256.hexdigest(name)}  #{name}\n" }.join
  run_attach = lambda do |releases, tag = 'v1.0.0', version = '1.0.0', overrides = {}|
    env = { 'TAG' => tag, 'VERSION' => version, 'RELEASES' => releases, 'SHA' => sha }.merge(overrides)
    File.write("#{dir}/calls", '')
    out, error, status = Open3.capture3(env, 'bash', '-eo', 'pipefail', '-c', stub + attach, chdir: dir)
    [status, out, error, File.read("#{dir}/calls")]
  end

  # A new tag: the draft is created without a body — no notes flag anywhere,
  # because MASON owns the draft's notes — and the five version-named files
  # ride the upload, which is the only other gh release call.
  status, _out, error, calls = run_attach.call('[]')
  expected_calls = "release create v1.0.0 --draft --verify-tag --target #{sha}\n" \
                   "release upload v1.0.0 --clobber #{files.join(' ')}\n"
  raise "Wrong release actions: #{error}\n#{calls}" unless status.success? && calls == expected_calls
  create_line = calls.lines.first
  raise 'Create must keep draft, verify-tag and target' \
    unless create_line.include?('--draft') && create_line.include?('--verify-tag') &&
           create_line.include?("--target #{sha}")
  %w[--generate-notes --notes --notes-file --notes-from-tag].each do |flag|
    raise "Create must not pass #{flag}" if calls.include?(flag)
  end
  raise 'Upload must be the only other gh release call' \
    unless calls.lines.length == 2 && calls.lines[1].start_with?('release upload')
  raise 'Wrong checksums' unless File.read("#{dir}/SHA256SUMS.txt") == sums

  # A build-tagged release (v{version}-{build}) attaches version-only names, so
  # the tag's build suffix never reaches a filename.
  status, _out, error, calls = run_attach.call('[]', 'v1.0.0-1', '1.0.0')
  raise "Wrong build-tag release: #{error}\n#{calls}" \
    unless status.success? && calls == "release create v1.0.0-1 --draft --verify-tag --target #{sha}\n" \
      "release upload v1.0.0-1 --clobber #{files.join(' ')}\n"

  # A reused tag must not latch onto a stale result: only a draft whose
  # target_commitish is the built sha is refreshed; every other match refuses.
  status, _out, error, calls = run_attach.call(
    %([{"tag_name":"v2.0.0","draft":false}]\n[{"tag_name":"v1.0.0","draft":true,"target_commitish":"#{sha}"}]))
  raise "Wrong draft refresh: #{error}\n#{calls}" \
    unless status.success? && calls == "release upload v1.0.0 --clobber #{files.join(' ')}\n"
  # A refusal happens before anything leaves the runner: no gh release call at
  # all, and a pre-upload marker that names the reason.
  [[%([{"tag_name":"v1.0.0","draft":true,"target_commitish":"0000000000000000000000000000000000000000"}]), 'protected'],
   ['[{"tag_name":"v1.0.0","draft":true}]', 'protected'],
   ['[{"tag_name":"v1.0.0","draft":false}]', 'protected'],
   ['error', 'lookup']].each do |releases, reason|
    status, out, _error, calls = run_attach.call(releases)
    raise "Refusal must exit 1: #{releases}" if status.success?
    raise "Refusal must make no gh release call: #{calls}" unless calls.empty?
    raise "Refusal must mark stage=pre-upload reason=#{reason}: #{out}" \
      unless out.include?("::release-step upload fail stage=pre-upload reason=#{reason}")
  end
  # A missing installer stops the run before any upload and names itself.
  File.delete("#{dir}/#{installers.last}")
  status, out, _error, calls = run_attach.call('[]')
  raise 'Missing installer must exit 1' if status.success?
  raise 'Missing installer must make no gh release call' unless calls.empty?
  raise 'Missing installer must name itself pre-upload' \
    unless out.include?("::release-step upload fail stage=pre-upload reason=missing-file name=#{installers.last}")
  File.write("#{dir}/#{installers.last}", installers.last)
  # A failed create or upload happens after the runner started shipping: the
  # marker says post-upload, and the failed call is the last one recorded.
  status, out, _error, calls = run_attach.call('[]', 'v1.0.0', '1.0.0', 'RELEASE_CREATE_FAIL' => '1')
  raise 'Failed create must exit 1' if status.success?
  raise 'Failed create must not upload' \
    unless calls.lines == ["release create v1.0.0 --draft --verify-tag --target #{sha}\n"]
  raise 'Failed create must mark post-upload' \
    unless out.include?('::release-step upload fail stage=post-upload reason=create')
  status, out, _error, calls = run_attach.call('[]', 'v1.0.0', '1.0.0', 'RELEASE_UPLOAD_FAIL' => '1')
  raise 'Failed upload must exit 1' if status.success?
  raise 'Failed upload must follow the create' \
    unless calls.lines.length == 2 && calls.lines.last.start_with?("release upload v1.0.0 --clobber ")
  raise 'Failed upload must mark post-upload' \
    unless out.include?('::release-step upload fail stage=post-upload reason=upload')
end

# GitHub serves a release's assets only under its id, never under a tag: the
# listing must find the draft the way the attach step does and then ask for
# that id's assets. Nothing in the workflows or the CI scripts may ask for the
# assets of a tag again.
raise 'The listing must ask for the assets of a release id' \
  unless list.include?('releases/$id/assets')
Dir['.github/**/*.{yml,yaml}', 'scripts/ci/*.sh'].each do |file|
  raise "#{file} must not ask for the assets of a tag" \
    if File.read(file).match?(%r{releases/tags/[^\s"']*/assets})
end

# The listing declares the draft's assets: one marker per asset with its size,
# the same names as the step output, then a done line or a missing-asset one.
# A failed lookup, no matching draft or more than one stops the run; a failed
# attach lists what is there and adds no done or fail line, so MASON can tell
# a failure before the upload from one after it.
asset_names = installers + ['SHA256SUMS.txt']
assets_json = asset_names.each_with_index.map { |name, index| { 'name' => name, 'size' => 11 + index } }
assets = JSON.generate(assets_json)
other_sha = '0' * 40
draft = { 'id' => 4815, 'tag_name' => 'v1.0.0-1', 'draft' => true, 'target_commitish' => sha }
listed = JSON.generate([draft,
                        { 'id' => 246, 'tag_name' => 'v0.9.0', 'draft' => true, 'target_commitish' => sha }])
Dir.mktmpdir do |dir|
  list_output = "#{dir}/output"
  run_list = lambda do |releases, listed_assets, attach_outcome|
    env = { 'TAG' => 'v1.0.0-1', 'VERSION' => '1.0.0', 'SHA' => sha, 'RELEASES' => releases,
            'ASSETS' => listed_assets, 'ATTACH' => attach_outcome, 'GITHUB_OUTPUT' => list_output }
    File.write(list_output, '')
    out, error, status = Open3.capture3(env, 'bash', '-eo', 'pipefail', '-c', stub + list, chdir: dir)
    [status, out, error, File.read(list_output)]
  end
  status, out, error, written = run_list.call(listed, assets, 'success')
  raise "Listing failed: #{error}" unless status.success?
  assets_json.each do |asset|
    raise 'Missing asset marker' \
      unless out.include?("::release-step upload assets name=#{asset['name']} size=#{asset['size']}\n")
  end
  raise 'Wrong assets output' unless written == "assets=#{JSON.generate(asset_names)}\n"
  raise 'Wrong done marker' unless out.include?("::release-step upload done sha=#{sha} assets=5\n")
  # One asset missing: the run fails after the upload and names the file.
  missing = assets_json.reject { |asset| asset['name'] == 'SHA256SUMS.txt' }
  status, out, _error, _written = run_list.call(listed, JSON.generate(missing), 'success')
  raise 'Missing asset must exit 1' if status.success?
  raise 'Missing asset must name itself' \
    unless out.include?('::release-step upload fail stage=post-upload reason=missing-asset name=SHA256SUMS.txt')
  # A failed releases lookup, a failed assets lookup, no draft for this tag and
  # sha, a published or another sha's release of the tag, and two drafts of it:
  # each stops the run with the list marker and no done or fail-elsewhere line.
  [
    ['error', assets, 'releases lookup'],
    [listed, 'error', 'assets lookup'],
    ['[]', assets, 'no draft'],
    [JSON.generate([{ 'id' => 7, 'tag_name' => 'v1.0.0-1', 'draft' => true, 'target_commitish' => other_sha }]),
     assets, 'another sha'],
    [JSON.generate([{ 'id' => 8, 'tag_name' => 'v1.0.0-1', 'draft' => false, 'target_commitish' => sha }]),
     assets, 'a published release'],
    [JSON.generate([draft, draft.merge('id' => 4816)]), assets, 'two drafts']
  ].each do |releases, listed_assets, why|
    status, out, _error, _written = run_list.call(releases, listed_assets, 'success')
    raise "A #{why} must exit 1" if status.success?
    raise "A #{why} must mark stage=post-upload reason=list: #{out}" \
      unless out.include?('::release-step upload fail stage=post-upload reason=list')
    raise "A #{why} must add no done line" if out.include?('::release-step upload done')
  end
  # A failed attach has already failed the run: the listing shows what is
  # there and adds no done or fail line.
  status, out, _error, _written = run_list.call(listed, assets, 'failure')
  raise 'Listing after a failed attach must succeed' unless status.success?
  raise 'Failed attach must add no done or fail line' \
    if out.include?('::release-step upload done') || out.include?('::release-step upload fail')
  # The assets of a tag are no path GitHub serves, so the stub refuses them:
  # the listing above would have failed against a workflow that asked for them.
  _out, _error, status = Open3.capture3({ 'TAG' => 'v1.0.0-1', 'RELEASES' => listed, 'ASSETS' => assets },
                                        'bash', '-eo', 'pipefail', '-c',
                                        stub + 'gh api --paginate "repos/{owner}/{repo}/releases/tags/$TAG/assets"')
  raise 'The stub must refuse the assets of a tag' if status.success?
end

# Every run of the workflow prints the same five step markers, so MASON can
# follow a run: release.yml prints secrets, version and upload; the shared
# test and package jobs print their own, CI runs included. The upload start
# and skip markers live in the gate script the publish job runs.
{
  '.github/workflows/release.yml' => %w[secrets version upload],
  'scripts/ci/release-gate.sh' => %w[upload],
  '.github/workflows/test.yml' => %w[test],
  '.github/workflows/package.yml' => %w[package]
}.each do |file, names|
  text = File.read(file)
  names.each do |name|
    raise "#{file} must emit ::release-step #{name}" unless text.include?("::release-step #{name} ")
  end
end
raise 'The gate must print the upload skip marker' \
  unless File.read('scripts/ci/release-gate.sh').include?('::release-step upload skip ')
raise 'The gate must print the upload start marker' \
  unless File.read('scripts/ci/release-gate.sh').include?('::release-step upload start ')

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

# codesign does not search a --keychain file to resolve the signing identity's
# certificate chain unless it is also on the user's keychain search list (man
# codesign; docs/decisions/4384-macos-signing.md). The import script must
# prepend the new keychain to the user search list, keeping every existing
# entry, before it looks for the identity, and must not touch the default
# keychain. The stub records every security call and answers find-identity
# from $IDENTITIES.
security_stub = <<~'SH'
  security() {
    echo "security $*" >> "$STUB_CALLS"
    case $1 in
      find-identity)
        if [[ -n ${IDENTITIES:-} ]]; then
          printf '%s\n' "$IDENTITIES"
        else
          echo '  1) ABC "Developer ID Application: Example (TEAM)"'
        fi
        ;;
      list-keychains)
        if [[ " $* " != *" -s "* ]]; then
          printf '    "/Library/Keychains/System.keychain"\n'
          printf '    "/Users/runner/Library/Keychains/login.keychain-db"\n'
        fi
        ;;
    esac
  }
  base64() { cat >/dev/null; }
SH
Dir.mktmpdir do |dir|
  calls_file = "#{dir}/security-calls"
  keychain = "#{dir}/scratchpad.keychain-db"
  run_import = lambda do |overrides = {}|
    File.write(calls_file, '')
    env = { 'RUNNER_TEMP' => dir, 'GITHUB_OUTPUT' => "#{dir}/output", 'STUB_CALLS' => calls_file,
            'APPLE_TEAM_ID' => 'TEAM', 'MACOS_CERTIFICATE_P12' => 'cDEy',
            'MACOS_CERTIFICATE_PASSWORD' => 'fixture-password' }.merge(overrides)
    out, err, status = Open3.capture3(env, 'bash', '-c',
                                      security_stub + 'source scripts/ci/import-macos-certificate.sh')
    [status, out, err, File.readlines(calls_file).map(&:chomp)]
  end

  status, out, err, calls = run_import.call
  raise "Import failed: #{err}" unless status.success?
  listed = calls.index { |line| line.start_with?('security list-keychains -d user -s ') }
  found = calls.index { |line| line.start_with?('security find-identity') }
  raise 'Import must put the keychain on the search list' unless listed
  raise 'The search list must be set before find-identity' unless found && listed < found
  read = calls.index { |line| line == 'security list-keychains -d user' }
  raise 'The import must read the search list before writing it' unless read && read < listed
  expected = "security list-keychains -d user -s #{keychain} " \
             '/Library/Keychains/System.keychain /Users/runner/Library/Keychains/login.keychain-db'
  raise "Wrong search list call: #{calls[listed]}" unless calls[listed] == expected
  raise 'The default keychain must not change' if calls.any? { |line| line.include?('default-keychain') }
  raise 'Import printed a secret' if (out + err).include?('fixture-password')

  # The import still fails unless exactly one matching Developer ID Application
  # identity is found: no identity at all, and two of them.
  status, _out, err, = run_import.call('IDENTITIES' => '  0 valid identities found')
  raise 'No identity must fail' if status.success?
  two = "  1) A \"Developer ID Application: One (TEAM)\"\n" \
        "  2) B \"Developer ID Application: Two (TEAM)\""
  status, _out, _err = run_import.call('IDENTITIES' => two)
  raise 'Two identities must fail' if status.success?
end

# Compose hides codesign's own error output in its log files, so a step right
# after Package prints them when that step failed on macOS. It runs only then
# (never for a green package, nor on Windows or Linux), prints only the
# codesign-* logs, and exits 0 when there are none, so the job stays red from
# the original failure alone.
package_index = steps.index { |step| step['id'] == 'package' }
log_step = steps[package_index + 1]
raise 'The codesign log step must come right after Package' unless log_step
raise 'Wrong log step name' unless log_step['name'] == 'Print codesign logs'
raise 'The log step must run only on a failed macOS Package step' \
  unless log_step['if'] == "failure() && runner.os == 'macOS' && steps.package.outcome == 'failure'"
delete_step = steps.find { |step| step['name'] == 'Delete signing keychain' }
raise 'Delete signing keychain must stay if: always()' \
  unless delete_step && delete_step['if'].to_s.include?('always()')

log_run = log_step.fetch('run')
Dir.mktmpdir do |dir|
  logs = "#{dir}/desktopApp/build/compose/logs/createDistributable"
  FileUtils.mkdir_p(logs)
  File.write("#{logs}/codesign-111-err.txt",
             "err: SecKeychainSearchCopyNext: The specified item could not be found in the keychain.\n")
  File.write("#{logs}/codesign-222-out.txt", "out: signed\n")
  File.write("#{logs}/createDistributable-out.txt", 'unrelated log')
  out, err, status = Open3.capture3('bash', '-eo', 'pipefail', '-c', log_run, chdir: dir)
  raise "Codesign logs were not printed: #{err}" \
    unless status.success? && out.include?('SecKeychainSearchCopyNext') && out.include?('out: signed')
  raise 'The step must print codesign-* logs only' if out.include?('unrelated log')
  raise 'The step must print each file name with its contents in a group' \
    unless out.include?("::group::desktopApp/build/compose/logs/createDistributable/codesign-111-err.txt\n" \
                        "err: SecKeychainSearchCopyNext")

  # A failed Package that left no codesign logs at all: the step succeeds.
  FileUtils.rm_rf("#{dir}/desktopApp")
  _out, err, status = Open3.capture3('bash', '-eo', 'pipefail', '-c', log_run, chdir: dir)
  raise "A missing logs folder must not fail the step: #{err}" unless status.success?

  # An existing but empty logs folder: the step succeeds too.
  FileUtils.mkdir_p(logs)
  _out, err, status = Open3.capture3('bash', '-eo', 'pipefail', '-c', log_run, chdir: dir)
  raise "An empty logs folder must not fail the step: #{err}" unless status.success?
end

# A hosted macOS machine can lose communication with the server or go
# unacquired, which fails a CI run that would pass on another machine (task
# #4964). ci-retry.yml watches the CI workflow and scripts/ci/ci-retry.sh gives
# such a run one more attempt: a failure on main, on the run's first attempt,
# with a macOS job failed. The fixtures run the script against a stubbed gh
# that answers the jobs list from $JOBS and records the rerun call.
retry_workflow = YAML.load_file('.github/workflows/ci-retry.yml')
retry_on = retry_workflow[true].fetch('workflow_run')
raise 'CI retry must watch the CI workflow' unless retry_on['workflows'] == ['CI']
raise 'CI retry must watch completed runs' unless retry_on['types'] == ['completed']
raise 'CI retry needs read access to contents and write access to actions' \
  unless retry_workflow.dig('permissions', 'contents') == 'read' &&
         retry_workflow.dig('permissions', 'actions') == 'write'
retry_job = retry_workflow.fetch('jobs').fetch('retry')
raise 'CI retry must only act on a failed run' \
  unless retry_job['if'].to_s.include?("github.event.workflow_run.conclusion == 'failure'")
retry_step = retry_job.fetch('steps').last
raise 'CI retry must run the retry script' \
  unless retry_step.fetch('run').include?('scripts/ci/ci-retry.sh')
raise 'CI retry must pass the run through' \
  unless retry_step.dig('env', 'RUN_ID') == '${{ github.event.workflow_run.id }}' &&
         retry_step.dig('env', 'RUN_ATTEMPT') == '${{ github.event.workflow_run.run_attempt }}' &&
         retry_step.dig('env', 'CONCLUSION') == '${{ github.event.workflow_run.conclusion }}' &&
         retry_step.dig('env', 'HEAD_BRANCH') == '${{ github.event.workflow_run.head_branch }}'
# The five ::release-step names belong to the release chain
# (docs/decisions/4663): the retry marks with ::ci-retry instead.
raise 'ci-retry.yml must not print a ::release-step marker' \
  if File.read('.github/workflows/ci-retry.yml').include?('::release-step')
retry_script = File.read('scripts/ci/ci-retry.sh')
raise 'ci-retry.sh must not print a ::release-step marker' if retry_script.include?('::release-step')

retry_stub = <<~'SH'
  gh() {
    case $1 in
      api)
        [[ $3 == */actions/runs/*/jobs ]] || return 1
        [[ ${JOBS:-ok} != error ]] || return 1
        echo "$JOBS"
        ;;
      run)
        echo "$@" >> calls
        [[ $2 == rerun && $4 == --failed ]] || return 1
        [[ ${RERUN_FAIL:-} != 1 ]]
        ;;
      *) return 1 ;;
    esac
  }
SH
jobs_blip = JSON.generate('jobs' => [
  { 'name' => 'test / test (ubuntu-latest)', 'conclusion' => 'success' },
  { 'name' => 'test / test (windows-latest)', 'conclusion' => 'success' },
  { 'name' => 'package / package (macos-x64)', 'conclusion' => 'failure' },
  { 'name' => 'package / package (windows-x64)', 'conclusion' => 'success' },
  { 'name' => 'package / package (linux-x64)', 'conclusion' => 'success' }
])
retry_script_path = File.expand_path('scripts/ci/ci-retry.sh')
Dir.mktmpdir do |dir|
  run_retry = lambda do |overrides|
    env = { 'RUN_ID' => '123', 'RUN_ATTEMPT' => '1', 'CONCLUSION' => 'failure',
            'HEAD_BRANCH' => 'main', 'GH_REPO' => 'owner/repo', 'JOBS' => jobs_blip }.merge(overrides)
    File.write("#{dir}/calls", '')
    out, error, status = Open3.capture3(env, 'bash', '-eo', 'pipefail', '-c',
                                        "#{retry_stub}source '#{retry_script_path}'", chdir: dir)
    [status, out, error, File.read("#{dir}/calls")]
  end

  # The blip itself: a failed macOS job on main, first attempt. The rerun
  # covers the failed jobs alone, and the run prints start and done.
  status, out, error, calls = run_retry.call({})
  raise "Retry failed: #{error}" unless status.success?
  raise 'Retry must not print a skip' if out.include?('::ci-retry skip')
  raise 'Wrong start marker' unless out.include?("::ci-retry start run=123 macos_jobs=1\n")
  raise 'Wrong done marker' unless out.include?("::ci-retry done run=123\n")
  raise 'Wrong rerun call' unless calls == "run rerun 123 --failed\n"

  # Every way out prints its reason and reruns nothing: a run that did not
  # fail, a branch that is not main, an attempt that is not the first, and a
  # failure with no macOS job in it — a failed job of another kind, or macOS
  # jobs that did not fail.
  [
    [{ 'CONCLUSION' => 'success' }, 'conclusion-success'],
    [{ 'CONCLUSION' => 'cancelled' }, 'conclusion-cancelled'],
    [{ 'HEAD_BRANCH' => 't4964' }, 'branch-t4964'],
    [{ 'RUN_ATTEMPT' => '2' }, 'attempt-2'],
    [{ 'JOBS' => JSON.generate('jobs' => [{ 'name' => 'test / test (windows-latest)', 'conclusion' => 'failure' }]) },
     'no-failed-macos-job'],
    [{ 'JOBS' => JSON.generate('jobs' => [
       { 'name' => 'package / package (macos-x64)', 'conclusion' => 'success' },
       { 'name' => 'package / package (macos-arm64)', 'conclusion' => 'skipped' }]) },
     'no-failed-macos-job']
  ].each do |overrides, reason|
    status, out, error, calls = run_retry.call(overrides)
    raise "A #{reason} skip must exit 0: #{error}" unless status.success?
    raise "A #{reason} skip must rerun nothing: #{calls}" unless calls.empty?
    raise "A #{reason} skip must mark the reason: #{out}" \
      unless out.include?("::ci-retry skip run=123 reason=#{reason}\n")
    raise "A #{reason} skip must not retry" \
      if out.include?('::ci-retry start') || out.include?('::ci-retry done')
  end

  # Two failed macOS jobs: both are counted, and the rerun still covers the
  # failed jobs of the run alone.
  status, out, error, calls = run_retry.call(
    'JOBS' => JSON.generate('jobs' => [
      { 'name' => 'package / package (macos-x64)', 'conclusion' => 'failure' },
      { 'name' => 'package / package (macos-arm64)', 'conclusion' => 'failure' }]))
  raise "Two failed macOS jobs must retry: #{error}" unless status.success?
  raise 'Wrong job count' unless out.include?("::ci-retry start run=123 macos_jobs=2\n")
  raise 'Wrong rerun call' unless calls == "run rerun 123 --failed\n"

  # A refused rerun fails the retry run itself, after the start marker.
  status, out, _error, calls = run_retry.call('RERUN_FAIL' => '1')
  raise 'A refused rerun must exit 1' if status.success?
  raise 'A refused rerun must mark the failure' \
    unless out.include?("::ci-retry fail run=123 stage=rerun\n")
  raise 'A refused rerun must still have asked' unless calls == "run rerun 123 --failed\n"

  # A failed jobs lookup stops the retry before any rerun.
  status, out, _error, calls = run_retry.call('JOBS' => 'error')
  raise 'A failed lookup must exit 1' if status.success?
  raise 'A failed lookup must rerun nothing' unless calls.empty?
  raise 'A failed lookup must not print done' if out.include?('::ci-retry done')
end
