---

id: "maintain-documentation"
title: "Maintain project documentation"
revision: 1
trailingNewlines: 0
description: "Review, audit, edit, and regenerate the project's Source Wiki documentation safely."
quadrant: how_to
---

# Maintain project documentation

## Goal

Review, maintain, and regenerate project documentation with the Source Wiki CLI while keeping generated Markdown out of direct edits.

## Review documentation

1. Run `source-wiki review` to list pages whose recorded source files have changed since their verification commit. A listed page needs review; the listing alone does not mean its content is incorrect.
2. Run `source-wiki audit /path/to/repository` to print a read-only JSON report of documentation findings. The audit does not modify files or access the Source Wiki database.
3. Inspect relevant pages with `source-wiki list [search text]` and `source-wiki read <page-id>`. Use `source-wiki history <page-id>` to inspect page edit history.

## Edit stored content

- Add a page with `source-wiki add '<page-json>'`; include its `id`, `title`, `quadrant`, `body`, and a short `description`.
- Update a page with `source-wiki update-page '<page-json>'`, including its `id`, current `expectedRevision`, and changed fields.
- Manage page sections with `create-section`, `update-section`, and `delete-section`, using the current section revision for updates and deletions. Use `delete <page-id>` only when removing a page is intended.
- Do not edit Source Wiki-generated Markdown or its frontmatter directly. Make changes through the Source Wiki commands, then regenerate the projection.

## Generate or import Markdown

Run `source-wiki generate` to render stored pages under `docs/`. `source-wiki update [docs-directory]` imports Markdown that already has Source Wiki frontmatter; it is not the normal editing path. For metadata-free legacy documents, use `source-wiki update --legacy --dry-run [docs-directory]` to preview a migration. Apply a legacy import only when migration is explicitly requested.

After changes, run `source-wiki audit /path/to/repository` again and check the rendered pages and their links.
