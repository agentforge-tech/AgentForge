# Create a Yuque Knowledge Base

Use a Yuque knowledge base to bring existing Yuque documents into AgentForge.

## Connect Yuque

1. Sign in to Yuque, open the target library's home page, and copy its URL from the address bar. A library URL looks like `https://www.yuque.com/<user-or-team>/<library>`.
2. In the same browser, open Developer Tools and go to **Application → Cookies → https://www.yuque.com**. Find `_yuque_session` and copy its **Value**. The session must have read access to the library.
3. Open **Agent Components → Knowledge Bases → New Knowledge Base → Yuque Knowledge Base**. Enter a name and description, paste the home page address into the linked library URL field, and paste the cookie value into **Open Token**. Confirm to create the library.

![Location of the Yuque _yuque_session cookie in Developer Tools, with its value hidden](/img/service/knowledge/yuque-open-token.png)

![Yuque knowledge base creation](/img/service/knowledge/yuque-create.png)

## Library layout and sync tools

Click the library card to open its detail page. The left panel shows the Yuque source, and the right panel shows the local copies synced to AgentForge.

![Yuque knowledge base showing the source tree on the left and synced local documents on the right](/img/service/knowledge/yuque-detail.png)

### Yuque source panel

| Control | When to use it |
| --- | --- |
| Refresh Directory | Reload the Yuque tree and its sync indicators. A blue dot means a local copy exists. Sync the document to bring its body into the local library. |
| Search and Reset | Filter the source tree by document title or restore the full tree. |
| Selection controls | Select or clear all items. Use **Select All Unsynced** to find items missing locally, or **Keep Unsynced** to narrow the current selection. Select an existing document directly to refresh its copy. |
| Sync Selected Documents | Import or refresh one or more documents. Start with one document to verify read access. |
| Sync Selected Directory | Select one directory at a time to sync its contents and descendants. Use this for an initial import or to refresh one area. |
| Sync All | Import the entire Yuque library and update matching local entries. Directory monitoring handles cleanup of entries removed from the source. |

Manual sync runs in the background and shows progress, elapsed time, and status. After a run, spot-check the saved body and source link in the right panel.

### Local knowledge base panel

| Control | When to use it |
| --- | --- |
| Refresh, Search, and Reset | Reload the local tree or filter synced documents by title. Refresh after a monitoring cycle to verify changes. |
| View Content | Select one document to preview the saved body, outline, and source link. |
| Copy Markdown | Combine and copy Markdown from the selected documents. |
| Delete Selected | Remove selected local copies. If a deleted document still exists in a monitored Yuque subtree, a later cycle may import it again. |
| Set Automatic Directory Sync | Register a synced directory and its descendants for ongoing synchronization. |

Use the library card to export the currently synced tree and Markdown as a ZIP. To replace an expired Open Token, edit the library from its card and use **Refresh Directory** to verify access. Keep the token out of screenshots and conversations.

## Set up automatic directory monitoring

1. Select a directory in the source panel and use **Sync Selected Directory**. Confirm that the directory appears in the local panel.
2. In the local panel, select one or more synced directories, click **Set Automatic Directory Sync**, and confirm. The eye icon marks a saved monitoring rule. Click that icon and confirm to remove the rule and keep the existing local copies.
3. Enable the scheduler in Service's `conf/application.yml` and restart Service. The deployment template also accepts the environment variable `AGENTFORGE_KNOWLEDGE_YUQUE_SYNC_ENABLED=true`.

```yaml
agentforge:
  knowledge:
    yuque-sync:
      enabled: true
      initial-delay-ms: 30000
      interval-ms: 300000
```

The scheduler is off by default. When enabled, the first check starts about 30 seconds after Service starts. Each subsequent check starts about five minutes after the previous one finishes. The scheduler runs on the server and continues when the browser is closed.

To verify monitoring, add or publish a test document in the monitored Yuque directory. After a cycle, refresh the local panel and check the body and source link. If it is missing, check the server setting, the eye icon, the Open Token, and Service logs containing `[yuque-auto]` or `[增量监控]`. Use manual sync when a change needs to be available immediately.

## Core design

Yuque holds the source material. AgentForge stores the local copy used by Agents, including the tree, Markdown body, and original URL. Manual and automatic sync share the same write path. The local library ID, Yuque library ID, and node UUID identify the entry to update. When vector search is enabled, indexing can follow the document write.

Each monitoring cycle groups rules by library. Directories in the same library share one fetch of the latest tree and one fetch of the recent updates list. Overlapping directories are deduplicated by node UUID. Each cycle compares the current remote tree, the recent updates list, and the saved local subtree.

| Match | Result |
| --- | --- |
| A node is present in the remote subtree and missing locally | Import the node or document, even when it does not appear in the recent updates list. |
| An existing document appears in the recent updates list after the sync timestamp | Refresh the local body. The check uses the publication time, falling back to the content update time. |
| A saved node belongs to the monitored subtree and is absent from its latest remote tree | Remove the local entry within that subtree. |

A library's monitoring rules share the most recent saved synchronization timestamp as their baseline. A run with additions or updates uses the shared batch sync flow and writes back the group's timestamp after processing. A deletion-only or unchanged run creates no sync record and leaves the timestamp as it was. If an entire monitored directory is missing from Yuque, the run logs an error for that library and continues with other libraries. Remove the old local rule, then sync and monitor the correct directory.

[Bind the synced knowledge base to an Agent](./bind-agent.md)
