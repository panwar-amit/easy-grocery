# Groczy Publish

Puts the catalogs online, products before the pages that show them, and then builds the search. The job is `groczyPublish`: start it in Backoffice (System > Background Processes > CronJobs) after a change in a Staged catalog, or after prices or stock changed.

After the installation of an extension with data, it starts by itself, once. Several installations in a row wait for each other: the oldest one starts the job, and one run can serve them all. If it fails, it is tried again for a few minutes; after that the log says so.

**Your own extension** gets the same with an ImpEx file that is the last one in its folder:

```
INSERT Task; runnerBean          ; contextItem(EasyCronJob.code) ; executionTimeMillis ; executionHourMillis ; expirationTimeMillis
           ; groczyPublishRunner ; groczyPublish                 ; 0                   ; 0                   ; 4102444800000
```

The configuration of the job names the catalogs, in their order, and the search index. Without that index it only puts the catalogs online.

**Uninstall:** the job goes. What is online stays online.
