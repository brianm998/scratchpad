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
  ['', '2.3.4'].each do |version|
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
