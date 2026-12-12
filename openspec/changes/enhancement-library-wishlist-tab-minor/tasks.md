# Tasks

## 1. Visit state and refresh trigger

- [x] 1.1 Add `selectedTab` (Your games | Wishlist) and a per-tab scroll anchor to `LibraryVisitState`, both reset by a fresh visit and kept across configuration recreation. Verify with new `LibraryScrollContextTest` cases: tab resumes within the window, resets to Your games after expiry or cold start, and each tab restores its own anchor.
- [x] 1.2 Replace `WishlistViewModel.setExpanded` and the `expanded` flag with `onWishlistShown()`, which calls the existing gated `refresh()`. Verify with a ViewModel test that no repository refresh runs until `onWishlistShown()`, and that repeated calls inside the freshness window make no further membership or price request (the gate itself is pinned by `WishlistRepositoryTest` SKIPPED_FRESH cases).

## 2. Tabbed Library layout

- [x] 2.1 Add a pinned M3 primary tab row ("Your games", "Wishlist") above the search field, shown only when the wishlist is configured, using string resources. Verify with a Compose UI test: tabs appear with credentials, are absent without them, and expose tab semantics with the selected state.
- [x] 2.2 Split the list so that Your games contains no wishlist content and keeps Focus first, while Wishlist renders the former section body without its collapsible header, with its own list and grid states. Delete `shouldShowWishlistSection` and the second in-search `wishlistSection` emission. Rewrite `LibraryWishlistReachabilityTest` to assert that Focus is the first section on Your games, that the Wishlist tab is reachable with an empty owned library, and that each tab keeps its scroll position across switches.
- [x] 2.3 Scope the owned-only controls (Tools, genre filter, active chips, ready-to-play line, HLTB attention row, lookup panel) to Your games, and hide the tab row while selection is active. Verify with a UI test: owned filters are absent on Wishlist and still set when returning, and the contextual bar replaces the tabs during selection, with Back exiting selection first.
- [x] 2.4 Call `onWishlistShown()` whenever the Wishlist tab becomes visible, whether by tap, link, or restored visit. Verify with a UI test that uses a fake repository: no wishlist request runs while only Your games is used, and one runs on the first switch.

## 3. Cross-tab search

- [ ] 3.1 Extend `LibraryWishlistSearch` to return the wishlist-only match count for Your games and the owned/shared match count for Wishlist, honouring overlap suppression and owned-only filters. Update `LibraryWishlistSearchTest` for the counts, the overlap case, and the filter exclusion.
- [ ] 3.2 Render one labelled link row at the top of each tab's search results when the other tab has matches, for example "3 wishlist matches" or "2 matches in Your games", which switches tabs and keeps the query. Verify with a UI test in list and both grid densities, including no link when the other tab has no matches.
- [ ] 3.3 Keep `WishlistSortUiTest` green with the sort retained across tab switches, density changes, and search entry/exit. Run `./gradlew :gamification:test :app:testDebugUnitTest`.

## 4. Goldens and integration

- [ ] 4.1 Update `MainScreenScreenshotTest` wishlist fixtures to select the Wishlist tab, add a Your games capture with a configured wishlist, and re-record the Library baselines with `./gradlew :app:recordRoborazziDebug` (see `docs/visual-regression-screenshots.md`). Verify `./gradlew :app:verifyRoborazziDebug` passes, and check by eye that `alternatives/library/wishlist-prices/dark/standard.png` shows the wishlist on its own tab.
- [ ] 4.2 Run the CLAUDE.md storage-boundary and haptics greps. Both must show no new matches. Run `./gradlew assembleDebug`.
- [ ] 4.3 On device, check that the tab switch, Back from each tab, visit resume onto Wishlist, and the offline Wishlist tab with cached entries behave as the delta specs describe.

## Workflow follow-up

- Open the PR with `make-pr`, archive the change with `/opsx:archive` once it merges, and confirm that `openspec/specs/app-ui` and `openspec/specs/wishlist` carry the synced requirements.
