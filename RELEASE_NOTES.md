# Caliber Companion Light 1.1.0

## Shelves tab

- New "Shelves" tab backed by the CWNG shelves API: `GET /api/v1/shelves` for the list and paged `GET /api/v1/shelves/{id}?sort=stored` for shelf contents.
- Each shelf shows its name and book count; books inside reuse the catalog grid/list cards, paging, details screen, reading, downloading, and the mark-as-read action.
- On an unfolded Fold the tab uses a two-pane layout: shelves on the left, shelf books and details on the right; on compact screens the panes stack with system Back navigation.
- Empty states are localized (no shelves / empty shelf) in English and Russian.

**Full changelog**: https://github.com/Shaur/Caliber-Companion-Light/compare/v1.0.2...v1.1.0
