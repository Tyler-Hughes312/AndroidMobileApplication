# Ticket Firestore + Search + Bar Link Design

## Context

The app already has Firebase Auth, Firestore, and Storage integration, plus ticket listing flows and bar details navigation. The requested changes are:

1. Ensure posted tickets are stored in Firebase and shared for all users.
2. Add modern search functionality for tickets.
3. Add a bar-page link that opens tickets for that specific bar.

The user confirmed:

- Firestore is the canonical source of truth for tickets.
- Search should support title, bar name, date, and price range.
- Bar link should open Store/Tickets pre-filtered for that bar with a clear filter option.

## Goals

- Make posted tickets globally visible via Firestore-first repository behavior.
- Improve Store tickets UX with modern filtering and clear state feedback.
- Improve bar-to-ticket discovery with direct contextual navigation.

## Non-Goals

- Building a separate server-side search service.
- Introducing a new denormalized search index collection in this iteration.
- Refactoring unrelated app architecture outside ticket and bar navigation scope.

## Recommended Approach

Use a Firestore-canonical data model with Room cache hydration, and perform UI filtering in the ViewModel for responsive user experience.

Why this approach:

- Ensures shared ticket data is consistent for everyone.
- Reuses current repository patterns that already hydrate Room from Firebase.
- Delivers modern UX quickly without complex backend indexing.

## Architecture

### Data Ownership and Sync

- `ticket_listings` in Firestore is the source of truth.
- Repositories read from Firestore first and hydrate Room cache.
- UI consumes repository outputs through existing ViewModels.

### Write Path

On create/update/delete ticket listing:

1. Validate input.
2. Write mutation to Firestore (`ticket_listings`).
3. Upsert/delete corresponding Room entity.
4. Emit updated UI state.

If Firestore write fails:

- Do not treat local-only data as committed.
- Surface failure state to UI for retry.

### Read Path

For listing tickets:

1. Fetch from Firestore.
2. Map to domain/UI models.
3. Refresh Room cache for local resilience.
4. Return data set for rendering and filtering.

Fallback behavior:

- If remote fetch fails, optionally display last cached Room content with stale-state messaging.

## UI/UX Design

### Store Screen: Modern Search and Filters

Add a persistent search/filter header in tickets view:

- Text query: matches ticket title and bar name.
- Date filter: specific date or nullable selection.
- Price range: min and max controls.
- Active filter chips.
- One-tap clear all.

Interaction behavior:

- Text input uses debounce for smooth typing.
- Filtering state lives in `TicketViewModel` (not local composable-only state).
- Clear empty-state:
  - "No tickets match your filters"
  - Action: "Clear filters"

### Bar Details: Context Link to Tickets

Add CTA on bar details:

- Label: `View tickets for this bar`
- Action: navigate to Store/Tickets with selected venue filter set

Store behavior on arrival:

- Bar filter is already active and visible (chip/tag).
- A `Clear filter` action restores full ticket list.

## Navigation and State

Use existing MainActivity state-driven navigation model:

- Extend Store route/state to accept optional preselected venue id.
- Preserve existing back-stack behavior and profile/chat/map flows.
- Keep bar filter isolated to ticket browsing state, not global app state.

## Error Handling

- Firestore write/read failures should surface user-friendly feedback.
- Maintain deterministic UI states:
  - loading
  - loaded
  - empty
  - error
- Prevent duplicate submissions during active write requests.

## Testing Strategy

### Repository Tests

- Firestore write success updates cache and returns success.
- Firestore write failure does not mark local-only success.
- Firestore read hydrates Room cache correctly.

### ViewModel Tests

- Query filter matches title and bar name.
- Date filter behavior (set and clear).
- Price range boundaries and combined filter logic.
- Clear all resets full ticket list.
- Preselected bar filter applies on initial load.

### UI Tests

- Store search controls render and update list correctly.
- Empty state appears for unmatched filters.
- Bar details CTA navigates to Store with active bar filter chip.
- Clear filter returns all tickets.

## Rollout Plan

1. Repository updates for Firestore-canonical ticket posting and reads.
2. ViewModel filter state and logic.
3. Store UI search/filter components.
4. Bar details CTA and pre-filtered Store navigation.
5. Add or update tests for repositories/ViewModels/UI.

## Risks and Mitigations

- Firestore query/index constraints:
  - Mitigation: keep initial filtering client-side after fetch.
- Mapping mismatch between Firestore docs and Room entities:
  - Mitigation: centralized mapper functions and tests.
- Navigation regressions:
  - Mitigation: focused state tests and manual smoke checks on page transitions.

## Acceptance Criteria

- Posted ticket listings are persisted in Firestore and visible to all users after refresh.
- Store tickets supports text, date, and price range filtering with clear modern controls.
- Bar details has a `View tickets for this bar` action that opens Store pre-filtered.
- User can clear bar filter and return to full ticket list easily.
