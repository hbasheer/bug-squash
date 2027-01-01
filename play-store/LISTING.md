# Google Play listing for Bug Squash

Everything to paste into Play Console, section by section. Lengths are checked against Play's limits.

## Files to upload

| Play Console field | File | Play's rule |
|---|---|---|
| App icon | `graphics/icon-512.png` | 512 x 512 PNG, up to 1 MB. Play rounds the corners itself. |
| Feature graphic | `graphics/feature-graphic-1024x500.png` | 1024 x 500 PNG or JPG, no transparency |
| Phone screenshots | `screenshots/*.png` (still to capture) | 2 to 8 images. Each side 320 to 3840 px, the long side at most twice the short side. The phone is 1600 x 720, so its screenshots are cropped to 1440 x 720. |

Suggested screenshots, in this order: a battle with bugs marching, a code review question, the review answered correctly with the x2 boost, the campaign menu, Settings with the code review switch and topic picker, the custom challenges screen. The files in `raw/` predate the Settings redesign, so capture these again from the current build.

## Store listing

**App name** (30 max)

```
Bug Squash: Code Conquest
```

**Short description** (80 max)

```
Conquer the world by spotting bugs in real code. A strategy game for developers.
```

**Full description** (4000 max)

```
Bug Squash is a strategy game for developers. Conquer cities on a real world map, and sharpen your code review skills while you do it.

HOW IT WORKS
Drag from your cities to send armies of bugs along the roads. Bugs that meet an enemy army fight on the way, and the city with more bugs wins. Every so often a code review pops up: find the buggy line or pick the right answer. Get it right and your cities produce twice as fast. Prefer pure strategy? Turn code review questions off in Settings.

530+ REVIEW PUZZLES ACROSS 19 TOPICS
Backend: Ruby, Rails, PHP, Python, Go, Java, SQL, HTTP & APIs
Frontend: JavaScript, TypeScript, React, CSS & accessibility
DevOps: Docker, Kubernetes, Git, Bash & Linux, CI/CD
Mobile: Kotlin, Swift

Puzzles are written like real pull requests: off-by-one loops, null checks, SQL injection, race conditions, leaked coroutines, missing indexes and more. Each answer explains why the code breaks.

500 LEVELS
Start with a few cities against one rival and work up to crowded maps with several bug armies at once. Easy, medium and hard puzzles each get their own review timer.

PICK WHAT YOU PRACTISE
Choose the topics you want in Settings. A Python developer can play only Python and SQL, and a mobile developer only Kotlin and Swift.

ADD YOUR OWN CHALLENGES
Write puzzles from your own team's real bugs in a simple YAML format, and play them in the campaign. You can also export the built-in puzzles as YAML to see how they're written.

PLAYS OFFLINE, NO ACCOUNT
No sign-up, no internet needed, and no personal data collected. Your progress stays on your phone.
```

**Release notes for version 1.0** (500 max)

```
First release: 500 levels, 530+ code review puzzles across 19 topics, custom YAML challenges and offline play. Code review questions can be turned off in Settings.
```

## Store settings

| Field | Answer |
|---|---|
| App or game | Game |
| Category | Strategy |
| Tags | Strategy, Puzzle, Educational (pick what Play offers) |
| Free or paid | Free. A free app can never be changed to paid later. |
| Contact email | Your public support email. It shows on the listing. |
| Website | Optional, for example the itch.io or GitHub Pages page |
| Privacy policy URL | Where you host `privacy-policy.html` |
| Countries | All countries |

## App content forms (Policy > App content)

**Privacy policy:** the hosted URL of `privacy-policy.html`.

**Ads:** No. The built-in dev tips are labelled TIP and aren't third-party ads.

**App access:** All functionality is available without special access. There are no logins.

**Content rating (IARC questionnaire)**

| Question | Answer |
|---|---|
| Category | Game, then "Puzzle, Strategy or Board game" if offered |
| Violence | No. Armies are small abstract bug sprites, with no blood or harm to people. |
| Fear, horror | No |
| Sexuality, nudity | No |
| Gambling (real or simulated) | No |
| Drugs, alcohol, tobacco | No |
| Bad language | No |
| Users can talk to or share content with each other | No |
| Shares the user's location | No |
| Digital purchases | No |
| Unrestricted internet access, such as a browser | No |

The expected result is Everyone, PEGI 3 or something similar.

**Target audience and content**

| Question | Answer |
|---|---|
| Target age groups | 16-17 and 18+. You can add 13-15, but under 13 brings in the Families policy. |
| Could the app unintentionally appeal to children? | No |

**Data safety**

The app has no ads SDK, no analytics and no internet permission, so it can't send data anywhere.

| Question | Answer |
|---|---|
| Does your app collect or share any of the required user data types? | No |
| Is all of the user data collected by your app encrypted in transit? | Not asked, because nothing is collected |
| Do you provide a way for users to request that their data is deleted? | Not asked, because there are no accounts |

Result shown on the store: "No data collected" and "No data shared with third parties".

**Other declarations**

| Form | Answer |
|---|---|
| Government app | No |
| Financial features | None |
| Health | None |
| News app | No |
| COVID-19 contact tracing or status | No |
| Advertising ID | No |

## Uploading

Build `app-play-release.aab` as described in `RELEASE.md`, then upload it under Testing > Closed testing.
