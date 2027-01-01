# Bind Knowledge Bases to an Agent

An Agent can use a custom library and a Yuque library together. Update a document in the custom library and verify a synced Yuque document before configuring the Agent.

1. Open **Agent Cockpit → Agent List**, then open the Agent configuration.
2. Choose **Detailed Configuration → Knowledge Bases**. Open the multi-select and add both libraries. Refresh the picker if a library was created recently.
3. Save the configuration and verify it in the debug panel. Publish or republish to apply the configuration to the published chat.

![Agent configuration with both knowledge bases selected](/img/service/knowledge/bind-agent.png)

The screenshot uses both library types from the local MySQL setup with example display names.

Try asking the Agent to find the test project steps in the *Product Operations Manual*, check the release prerequisites in the *Yuque Release Guide*, read the matched documents, and cite the sources. In debug mode, expand the execution timeline to inspect the tool calls. Hover over an inline source icon to see the title and full address.

![Knowledge-base tool calls and answer citations](/img/service/knowledge/agent-chat.png)

The screenshot uses a sample conversation and tool results to show the debug interface and citation preview.

## Built-in knowledge tools

| Built-in tool | What it does |
| --- | --- |
| `searchKnowledgeDocuments` | Validates the library ID, finds keyword candidates, and merges optional vector candidates. Returns matching documents and relevant passages after library checks and deduplication. |
| `browseKnowledgeDirectory` | Validates the library and lists folders and documents by parent, depth, and page. |
| `queryDocumentsDetail` | Reads the body and source URL of a document matched by name or ID in the selected library. |
| `queryDocumentDetailByVisitUrl` | Reads a document from an allowed library by its access URL. Yuque documents can be matched by path. |

## How the tools are wired and how retrieval works

**Registration and access.** When the ReAct Agent starts, the runtime loads the library IDs in its configuration. If at least one library is available, it registers the four tools and adds the library names, IDs, tool instructions, and citation rules to the system prompt. The server checks that requested libraries and returned documents belong to the Agent's configured scope. A call with `knowledgeId` operates on one library, so the Agent can make separate calls and combine results across libraries. URL lookup matches stored addresses in the bound libraries and can match a Yuque URL by path.

**Keyword and vector retrieval.** Keyword search matches local document titles and Markdown bodies. With vector search configured, the tool also embeds the question and searches Milvus for related passages. It uses the document IDs to load the local records, verify library ownership, and merge and deduplicate the results. Documents with more matching passages rank higher. Keyword retrieval remains available when vector search is disabled or its lookup fails. Both library types use the same tools, and Yuque document reads use the synced local copy.

**From lookup to citation.** Browse by `parentUuid` and page when you need to discover the tree. For a keyword query, search for candidates first, then pass a result's numeric `id` to the `ids` parameter of `queryDocumentsDetail` to read the body. The node UUID identifies a directory for browsing, while the detail tool takes numeric document IDs. When the original URL is already available, look up the document by `visitUrl`. The Agent uses the returned body to answer and the returned `visitUrl` to cite the source.

If a debug run finds no results, check the requested `knowledgeId`, verify that the Yuque body has synced, and look for the keyword in the title or body.
