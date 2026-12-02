---
label: Resource Files
order: 78
---

# Resource Files

The files of [resources](../resources.md) (the images learners add to their chats, uploaded files) are stored in the
data folder of each user, in `data/<login>/images` and `data/<login>/resources`. Deleting a resource, or replacing its
content, only changes the database: the file stays on the disk, and the [cleanup](cleanup.md) does not remove it.
**Resource Files** finds the files that nothing uses any more, lets you download them, and deletes them to free the space.

## Cleaning up the files

1. Open the **Resource Files** tab of the Admin page and click **Scan files**. A progress bar shows the folders being
   read. Nothing changes yet.
2. The table lists the files **that no resource points to**, with the path, the size and the date. All of them are
   ticked: untick what you want to keep (**Select all** and **Select none** change all of them). A line above the
   table says how many files are unused, their total size and how many are ticked.
3. To keep a backup, click **Download as ZIP** for the ticked files, or the arrow in a row for one file.
4. **Delete selected** removes the ticked files from the disk after you confirm. **Close** empties the table and
   deletes nothing.

!!!warning
Deleted files can't be brought back. If in doubt, download them as a ZIP first.
!!!

## What counts as used

A file is used when **any resource of any user** points to it, a deleted one too: a resource in the
[Trash](../trash.md) can be restored, and its image must still be there. A deleted resource's file shows up here only
after the [cleanup](cleanup.md) has removed the resource from the database. Files of replaced content and of failed
uploads show up straight away.

Only the `images` and `resources` folders of the users are read, including those of deleted users, whose files count as
used until the cleanup purges them. A file uploaded after the scan is never deleted: **Delete selected** reads the
database again first. **Stop** on the progress bar cancels a long scan.
