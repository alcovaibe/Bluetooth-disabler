# Archiving old public release downloads

This is a reviewed, one-time cleanup of the public releases recorded in
`cloudflare/downloads-counter/retired-release-assets.json`. Latest is selected
by GitHub's `/releases/latest` API and must match the reviewed manifest; drafts,
including v1.6.4, are excluded. Both APKs and all other uploaded files are removed
from older published releases, including prereleases. Release titles, descriptions,
tags and commits are not changed. GitHub-generated source ZIP/tar.gz links are not
uploaded release assets and cannot be removed individually while keeping the tags.

The manifest records asset IDs, names, sizes and download counts from GitHub.
The public APK counter uses live counts when assets exist and the archived counts
only for missing IDs, avoiding duplicate counting and preserving history. If an APK
count, asset identity or Latest changes before deletion, cleanup fails closed.
Update the reviewed manifest in another PR if that happens. There is a small
unavoidable window between the final metadata read and the DELETE request where
a new download could be registered. GitHub does not offer a conditional asset DELETE.

On merge of the manifest into main, the cleanup workflow runs its offline tests and
then deletes only the reviewed assets. A maintainer can run the workflow manually
on main with apply unchecked to preview or checked to retry. Deletion is irreversible
and individual API requests may succeed before a later request fails; reruns safely
skip already deleted assets. After cleanup the counter's scheduled deploy refreshes
the public badges. Future releases are not automatically cleaned; update the manifest
and review the new Latest before another cleanup. No Actions build artifacts are touched.
