# Create a Custom Knowledge Base

Use a custom knowledge base for manuals, procedures, and FAQs authored in AgentForge.

1. Open **Agent Components → Knowledge Bases → New Knowledge Base → Custom Knowledge Base**.
2. Enter a name and description, such as *Product Operations Manual*, and confirm.
3. Open the library card and add a folder or document from the left-hand tree.
4. Select the document, click **Edit**, enter a searchable title and the content, then click **Update**.

![Custom knowledge base creation](/img/service/knowledge/custom-create.png)

## Library layout and document tools

Open the custom library card and select a document to see the tree on the left, the document in the center, and the outline on the right.

![Custom knowledge base showing the folder tree, document content, and outline](/img/service/knowledge/custom-detail.png)

| Area | What you can do |
| --- | --- |
| Document tree | Use **+** to create folders or documents. Select a document to open it, use an item's menu to add children or delete it, or drag items to rearrange the tree. Use **Search Knowledge Base** to find documents by title or content. |
| Document pane | Click **Edit** to change the title or body and add lists, code, images, or attachments. Click **Update** to save. In reading mode, use the toolbar to copy Markdown or share the browser URL with a reader who has access. |
| Outline | Select a heading to jump to that section. Expand or collapse the outline as needed. |

Use the library card to export the folder structure and Markdown as a ZIP. Import a ZIP produced by AgentForge to create or update a library. An import can overwrite a document with the same path and name, while existing documents absent from the ZIP are retained.

AgentForge stores the documents locally. Keyword search works by default. Configure Embedding and Milvus under **System Settings → Knowledge Base Settings** to use optional vector search.

## Core design

- **Folders and documents share a tree.** Each node has a stable UUID. Its parent and sibling order determine its position. A document URL uses the library's stable identifier and the document UUID, so the URL stays valid after a rename or move.
- **Content and search indexes are stored separately.** The relational database holds the tree and Markdown, while images and attachments are managed as files. With vector search enabled, AgentForge splits Markdown by heading, generates embeddings, and stores them in Milvus. Saved content remains readable and searchable by keyword if indexing fails.
- **ZIP import restores the directory structure.** The export includes the tree, Markdown, and resources it can package. Import matches entries by parent path, node type, and title. This supports migration between installations and preserves existing documents absent from the ZIP.

[Bind the knowledge base to an Agent](./bind-agent.md)
