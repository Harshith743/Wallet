# CLAUDE.md

## Workflow Rules

1. **Always use plan mode.** Plan every action in plan mode before executing it, so the work is thorough and clean.

2. **Get a second opinion from Fable 5.1 while in plan mode.** Before finalizing a plan, have Fable 5.1 (Agent tool with `model: "fable"`) re-validate it and give a second opinion. Include its feedback in the plan before asking for approval.

3. **Log every change in `changes.md`.** After every change, add an entry to `changes.md`. The file must exist in the current folder or one of its parent folders. Use the nearest one, and if none exists, create it at the repository root. Each entry should include the date, the files touched, and a short description of the change.

4. **Report filenames and commit messages after every change.** After every change, list the changed files with a suggested commit message for each. If the files belong to separate logical changes, split them into several commits to keep the history clean, and say which files go in which commit.
