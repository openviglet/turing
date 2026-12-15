# Set aside

## Block CD — turing.viglet.org relevance pass (2026-10)

- ⏸ **T1093** (deps: —) **The AEM page ranks 36th to 44th for the AEM queries, and almost nothing links to it** — set aside (Needs the owner's Search Console export.): Measure the four AEM queries for /aem-search/ in Search Console against the 2026-10 baseline once Google has recrawled the page. → §CXV.1
- ⏸ **T1095** (deps: —) **Compare, migrate, persona and the four features pages had no impression in 90 days** — set aside (Needs the owner's Search Console export.): Re-read Search Console for the seven pages a month after the deploy and merge any feature page still without impressions. → §CXV.3

## Block BV — The quality gate stops at the package boundary

## Block CJ — Releases ship from the repository the README names

- ⏸ **T1184** (deps: —) **An evaluator cannot see the admin console without installing** — set aside (Needs a login on the demo host.): Turn turing.guest-console on at the demo host. → §CLXI.5

## Block AR — Live-demo search & chat quality (Lucene parity gaps, §XLI)

## Block CL — SN sites for research and memory archives

- ⏸ **T1221** (deps: —) **Turing was never read end to end as an education and memory site uses it: pt_BR, OCR, images, audio, flows** — set aside (Needs the client's lab and content.): A school client uses nearly every visitor feature at once; one analysis finds its gaps cheaper than production. → §CLXVII.2

## Block CT — The WordPress plugin (Viglet Turing Search)

- ⏸ **T1255** (deps: T1252 ✅) **The WordPress plugin workflow's release job has never run on a real GitHub runner** — set aside (Waits on a plugin release.): Run 47445576890 ran check, admin, plugin-check and e2e green; the release job runs on the first dispatch that publishes a version. → §CLXXXII.4
- ⏸ **T1257** (deps: T1251 ✅, T1254 ✅, T1255 ✅) **The plugin README has no video player and the release carries no video or captions** — set aside (Needs the owner's video files and GitHub web editor.): Left: the README player, via GitHub's editor, and the videos and captions on the release. → §CLXXXII.7
- ⏸ **T1400** (deps: —) **A site in Portuguese gets the directory's plugin in English: its pt_BR strings are not on translate.wordpress.org** — set aside (Needs the owner's WordPress.org account: PTE role, .po import.): The --wporg zip drops the bundled pt_BR. → §CLXXXII.42
- ⏸ **T1463** (deps: T1461 ✅) **A field's Thesaurus fold cannot be declared in the manifest, only set in the console** — set aside (Waits on a viglet-core release declaring foldByThesaurus.): A site provisioning fields from a source still marks each folding field by hand. → §CLXXXII.84

## Block DD — Spotlights reach search on every engine and every new site

## Block DG — Lucene search answers any query a visitor types

## Block DJ — One work from several sources is one search result

## Block DM — An instance dedicated to one client admits whom the client lists

