# Architecture

## ADR 001 — Keep Spring Boot and MongoDB

The clients already consume a versioned workspace and signed revision model. Retain Java 21, Spring Boot and MongoDB to keep historical revision identifiers and avoid converting signed content. In partitioned mode WorkspaceRepository reads tenant rows and uses the workspace version and replica-set transactions for changes. API services enforce relationships that SQL foreign keys would otherwise express. Out-of-band writes bypass those checks. Prohibit them and independently reconcile references after recovery.

The browser and Flutter use authenticated HTTP. The app owns permissions, worker leases and encrypted storage. The private document worker parses and recognizes pages. Verified text is a human edit. Advisory scores, submitted marks and signed approvals are distinct. Public demo code stays separate. See [schema](DATABASE_SCHEMA.md), [API](API_REFERENCE.md) and [threats](../qa/FINAL_SECURITY_AUDIT.md).
