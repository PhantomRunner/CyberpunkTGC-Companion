# Permission to distribute Cyberpunk TCG Companion

**Public release on hold • Reviewed 18 December 2026**

The public terms below leave several uses unresolved. Keep the player APK and real catalog private while seeking written clearance. The [MIT license](LICENSE) covers the original code and fictional Companion Lab data. See [NOTICE.md](NOTICE.md) for exclusions. Even a branded source release with fictional cards needs a review of the app name and mobile app policy.

This is a release checklist based on public information. No permission is recorded here. The email drafts below are unsent.

## What needs clearance

### Android app and branding

[CD PROJEKT RED’s Fan Content Guidelines](https://www.cdprojektred.com/en/fan-content) mention companion software in section 1. Section 3(e) specifically asks fans to refrain from making mobile apps related to its games. [CDPR describes the physical TCG](https://press.cdprojektred.com/en/news/1816/cyberpunk-trading-card-game-launches-kickstarter-campaign) as based on Cyberpunk 2077 and Cyberpunk: Edgerunners. The guidelines leave the status of a utility for that licensed physical game unclear.

Ask CDPR to confirm the scope or grant an exception in writing. Include the title, public repository, sample build, screenshots and APK. Free distribution, an unofficial label and removing artwork alone leave this question open. Section 5 explicitly rules out treating silence as approval.

### Card faces, text and illustration rights

The [official TCG site](https://cyberpunktcg.com/) identifies WeirdCo as producer and CD PROJEKT RED as licensor. The [site terms, sections 5–6](https://cyberpunktcg.com/terms-of-service), require written permission to reproduce website material and prohibit automated scraping. These terms concern that site. The app uses a separate provider.

WeirdCo’s [creator guidelines, items 04 and 08](https://cyberpunktcg.com/creators), address program members and restrict licensing fan creations. Neither those guidelines nor the [marketing downloads](https://cyberpunktcg.com/marketing-materials) explicitly authorize this distribution. Ask which catalog fields, editions, promo art and card faces each party can clear, including resizing and display. Request any required [artist credits](https://www.cdprojektred.com/en/blog/201/adam-smasher-jackie-welles-and-v-behind-the-art-of-cyberpunk-tcg) and referrals for third-party rights.

[R. Talsorian Games’ homebrew policy](https://rtalsoriangames.com/homebrew-content-policy/) covers specific uses of its RPG material, including some free app features. It offers no clear permission for WeirdCo card images. Check with the publishers whether additional licensors are involved.

### Deckodex API and image hosting

[Deckodex’s API documentation](https://deckodex.com/developers) supports downloading and locally caching the [game JSON](https://deckodex.com/api/v1/cyberpunk/cards) and requests links to canonical records. Its [terms, sections 4 and 8](https://deckodex.com/terms), restrict automated bulk extraction and acknowledge third-party rights. The [dataset’s IP notice](https://github.com/deckodex/tcg-data/blob/main/LICENSE) reserves card content to its owners.

Confirm redistribution of the snapshot and access to the image host separately. Pause bulk image downloads until the provider clarifies the permitted method. Catalog updates can fetch many missing images to generate thumbnails even when nobody taps **Full image**.

## Draft requests

### Send separately to CDPR and WeirdCo

Use [CDPR Legal](https://www.cdprojektred.com/en/fan-content) at legal@cdprojektred.com and [WeirdCo’s general contact](https://www.weirdco.net/contact) at community@weird-company.com. Ask WeirdCo to route the request to licensing.

**Subject — Permission for an unofficial Android companion for the physical Cyberpunk TCG**

Hello,

I’m developing Cyberpunk TCG Companion, a free, unofficial English/Russian Android utility for scanning physical cards, managing collections and building decks. It has no gameplay simulation. I’d like to publish the APK worldwide through GitHub Releases. The original code and fictional sample data would be MIT licensed, allowing commercial reuse of those parts. Game content would be excluded.

Could you confirm whether CDPR’s section 3(e) applies and, if necessary, grant an exception or direct me to the appropriate team? May I use the proposed name in the app, public repository and release materials?

For the rights you control, could you authorize the following uses?

- Distribute an offline catalog of card names, numbers, stats and rules text.
- Bundle WebP card thumbnails up to 256 × 384 pixels and generate local JPEG previews during updates with a target width of up to 512 pixels.
- Display and cache full images on request and show cards in screenshots.

I plan to use Deckodex subject to its permission. Is there a preferred source?

Please specify covered sets and variants, required credits, duration, territorial limits, update and redistribution conditions, and any further approvals needed. I can provide a private preview and asset list.

Thank you,

[Name and contact details]

### Send to Deckodex

Use [Deckodex’s contact](https://deckodex.com/about) at contact@deckodex.com.

**Subject — Cyberpunk TCG API snapshot and image access for a free Android app**

Hello,

I’m preparing a free Android collection and deck manager for distribution on GitHub. I’m seeking separate clearance from the game rights holders.

Under your API and acceptable use terms, may I bundle the Cyberpunk card JSON in the APK and refresh it manually on devices? May a build tool fetch all referenced images from img.deckodex.com to create bundled thumbnails, and may devices fetch missing images for thumbnail updates and cache full images on demand?

Please confirm approved endpoints or an alternative feed, request limits, caching and redistribution conditions. Card details link back to Deckodex. Would you require additional attribution?

Thank you,

[Name and contact details]

## Before each release

1. Keep written replies and an inventory of permitted assets, sources, uses, expiry dates and restrictions privately. Resolve any referrals. Do not assume approval extends to forks, mirrors or future sets.
2. Verify that both the APK and live updates stay within the approved scope. Exclude unapproved material and disable any unsupported download path. Check required credits, disclaimers and removal procedures.
3. Review the public Git history, screenshots and release attachments for excluded files. Keep the release on hold while any required approval remains unresolved.
