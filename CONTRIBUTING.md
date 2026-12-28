# Contributing

Start with the [build guide](docs/BUILD.md). For a small fix, fork the repository, create a branch from `main` and keep the pull request focused on one change.

1. Write a regression test with synthetic data where possible. Use a disposable profile for manual tests.
2. Run `pwsh -File scripts/build.ps1 -CheckOnly`. Stage individual paths and inspect `git diff --cached`.
3. Run `node scripts/audit.mjs`. This checks the index. It cannot detect every secret, licensing problem or file embedded in media.
4. Explain the user-visible change, what you tested and what remains unverified. Mention AI assistance and identify any borrowed code, its source and its license.
5. Use English for documentation, issue reports and pull requests. Keep translated UI strings in the appropriate language resources.

Never contribute games, saves, firmware, keys, translated game patches, extracted sprites, game audio, private logs, absolute paths, player identifiers or compiled files. Keep screenshots on empty-device menus. Do not add instructions to obtain copyrighted game content.

## Changes that touch progress

Check identity, party order, storage capacity and item counts before and after a restart. Test interrupted transfers, delayed acknowledgements and duplicate inputs. A missing confirmation must never grant a second copy. Avoid work on the render thread that can be deferred to a worker.

Contributions follow the license of the component being changed. Read [the license map](THIRD_PARTY.md). Submit only material you have permission to contribute. Treat contributors and players respectfully. Report security issues [privately](SECURITY.md).
