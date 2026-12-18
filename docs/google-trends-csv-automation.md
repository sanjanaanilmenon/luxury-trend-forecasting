# Automating Google Trends CSV Downloads with Claude Code

A plan for automating the weekly Google Trends CSV downloads from VS Code, using Claude Code to build and maintain the automation.

## Caution first

Google Trends has no download API, so automating the CSV export means driving a browser against the website. That is the same gray area as the scraper providers, and Google may rate limit you or show a CAPTCHA. If a CAPTCHA appears, have the automation stop and tell you rather than looking for a workaround.

## Two ways to do it

**A. Claude Code writes a Playwright script (recommended).** The script opens the Trends page for each batch of terms, downloads the CSV and uploads it to the import endpoint. Claude Code helps you write it and repair it when Google changes the page. Runs are deterministic, free and fast.

**B. A Claude agent drives the browser each week.** Claude Code runs headless with a browser tool and does the clicking itself. It adapts to page changes, but every run costs tokens, takes longer and can wander off task. Use it only as a fallback for when the script breaks.

## Setting it up from VS Code

1. **Install the extension.** Search "Claude Code" in the Extensions view. Any paid Claude subscription or a Claude Console account works for signing in. The extension bundles its own copy of the CLI for the chat panel, so to run `claude` in VS Code's terminal you also need the standalone CLI install.
2. **Add a browser tool (only needed for option B, or while building the script).** The Playwright MCP server is added with `claude mcp add playwright npx @playwright/mcp@latest`.
3. **Ask Claude Code to build the script.** Example prompt: "In `tools/trends-download/`, write a Playwright script that reads `terms.csv`, splits terms into batches of 4 plus the anchor term, opens Google Trends for the US over the weekly-resolution date range using URL parameters (`q`, `geo`, `date`), downloads each CSV into a dated folder, and stops with a clear message if it hits a CAPTCHA or rate limit. Then POST each file to `/api/admin/trends/import`." Driving the page through URL parameters is much steadier than clicking around.
4. **Test on one batch first,** then run a few batches and compare the results with a manual download.
5. **Schedule it from your own machine.** Headless mode runs `claude -p "your task"`, which does the work, prints a result and exits, like any shell command. You can wrap your script, or a headless Claude run, in cron, launchd or Windows Task Scheduler. Avoid GitHub Actions for this step: shared datacenter addresses are more likely to be challenged by Google than a home connection.

## If you use headless Claude (option B)

- Pre-approve the tools it needs and set cost caps, because it cannot pause to ask you. The `--max-budget-usd` flag is one such cap.
- For unattended runs, check the authentication docs for whether to use an API key or your subscription login.
- Keep `terms.csv`, the anchor term and the weekly checklist in a `CLAUDE.md` file in the repo, so every run starts with the same rules.

## Watch-outs

- **Rate limits**: add random pauses between downloads and keep batches small.
- **Bad files**: make the import endpoint reject bad files (see section 9.2 of the requirements doc), so a half-failed run cannot corrupt your data.
- **Silent failures**: send yourself a short result summary (files downloaded, files rejected) after every run.
- **Untested**: none of this has been tested against the live Trends site, and the behavior of its download button under automation is unconfirmed. Prove the single-batch version works before building the schedule.

## Next step

Add this to `requirements.md` as section 9.3 (automated CSV download), covering the script's responsibilities and failure handling.
