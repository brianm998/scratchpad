# Exercise the workflow's Bash with fixture installers, without invoking Gradle.
require 'fileutils'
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

# Exercise release validation and the actual publish step without a token or network.
require 'open3'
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
