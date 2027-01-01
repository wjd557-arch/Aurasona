# Before distributing an Aurasona APK

- [ ] Identify the release tag, signed APK, flavor, ABI and exact commit. Compare actual packaged libraries and notices with the build inputs. Review the dependency report, assets, fonts, models and bundled components outside this runtime inventory. Preserve upstream notices, warranty terms, dated changes and applicable interactive legal notices.
- [ ] Check the release against the original BitChord revision. Trace any code taken from Melo or other upstreams separately, including files with different licenses. Review Spotify's terms for your distribution.
- [ ] Collect the matching Debian source package and Debian copyright files for the actual binaries. On a Debian system configured with the matching signed snapshot and deb-src entries, run `apt-get source --download-only glibc=2.41-12+deb13u5`. Keep the signed .dsc and all referenced archives. Verify the signature and SHA256 checksums. Confirm the actual GCC package versions and applicable exception conditions. Preserve all applicable notices and supply corresponding runtime sources as required.
- [ ] Include Square's exact modifications, dates, build inputs, scripts and instructions to reproduce the shipped binaries. Verify rebuilding, replacing and relinking the modified library. Check whether installation information is needed. Test without relying on continued availability of Square's APK. The included four C files and upstream notes alone do not establish reproducibility.
- [ ] Publish the exact app source and complete corresponding source materials with each APK. Include scripts and instructions for building and installing, excluding private signing credentials. Test the links as a signed-out visitor. Keep the materials accessible for as long as required.

## Suggested release text

Replace the placeholders with tested public links before publishing.

- [App source and build scripts](APP_SOURCE_URL)
- [Runtime sources, patches and build instructions](RUNTIME_SOURCE_URL)
- [Third-party notices and licenses](NOTICES_URL)

## Square v2.14.1 release assets

- [ ] Publish `Aurasona-Runtime-Sources-2.14.1.zip` with the APK on the same release page and verify its SHA-256 against THIRD_PARTY_NOTICES.md. Include direct links to the matching app source and runtime archive.
- [ ] Verify the final ARM64 APK against third_party/square-2.14.1/arm64.sha256 and all six notice assets. Test the replacement procedure in the archive on a separate checkout.
- [ ] Revisit this inventory if Square, the runtime, or the final artifact changes.
