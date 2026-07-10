# Failure Templates by Functionality

## Ingestion Pipeline

| Template | Scenario | Injection Point | Rules |
|---|---|---|---|
| **Bulk Indexing Under Pressure** | Coordinating node throttled + remote translog uploads slow — tests client retry and backpressure | Coordinator (outbound), Data nodes (blob) | Rule 1: `{"experiment":{"type":"error","errorCode":429,"errorMessage":"circuit_breaking_exception","errorRate":0.3},"scopes":[{"type":"action","allow_globs":["indices:data/write/bulk"]}],"target":"TRANSPORT","duration_ms":300000}` <br> Rule 2: `{"experiment":{"type":"latency","delayMs":2000,"jitterMs":800,"sample":0.5},"scopes":[{"type":"blob","blobs":["translog"],"operations":["write"]}],"target":"BLOB","duration_ms":300000}` |
| **Replication Lag + Segment Upload Failure** | Primary-to-replica replication delayed while remote store segment uploads fail — tests data durability guarantees | Source: primary data node (outbound to replica), Data nodes (blob) | Rule 1: `{"experiment":{"type":"latency","delayMs":2000,"jitterMs":500,"sample":0.1},"scopes":[{"type":"action","allow_globs":["indices:data/write/bulk[s]"]}],"target":"TRANSPORT","duration_ms":300000}` <br> Rule 2: `{"experiment":{"type":"error","errorCode":500,"errorMessage":"InternalError","errorRate":0.1},"scopes":[{"type":"blob","blobs":["segments"],"operations":["write"]}],"target":"BLOB","duration_ms":300000}` |
| **Ingestion During AZ Degradation** | One AZ has packet loss on transport + throttled blob writes — tests whether docs are lost or duplicated | Target: all nodes in affected AZ (transport + blob) | Rule 1: `{"experiment":{"type":"packet_drop","dropRate":0.15,"dropRequests":true,"dropResponses":false},"scopes":[{"type":"node","attributes":{"zone":"us-east-1c"}}],"target":"TRANSPORT","duration_ms":600000}` <br> Rule 2: `{"experiment":{"type":"throttle","maxRequests":10,"windowMs":1000,"delayMs":3000,"errorRate":0.3,"errorMessage":"503 SlowDown"},"scopes":[{"type":"blob","operations":["write"]}],"target":"BLOB","duration_ms":600000}` |

---

## Search

| Template | Scenario | Injection Point | Rules |
|---|---|---|---|
| **Search Under Partial Node Degradation** | One data node slow on search + CPU saturated — tests replica fallback and coordinator timeout handling | Target: specific data node (source of slow responses) | Rule 1: `{"experiment":{"type":"latency","delayMs":5000,"jitterMs":1000,"sample":0.3},"scopes":[{"type":"action","allow_globs":["indices:data/read/search*"]},{"type":"node","names":["data-node-1"]}],"target":"TRANSPORT","duration_ms":120000}` <br> Rule 2: `{"experiment":{"type":"cpu_burn","cpuUtilization":0.9,"threadCount":4,"durationMs":120000},"scopes":[{"type":"node","names":["data-node-1"]}],"target":"TRANSPORT","duration_ms":120000}` |
| **Search With Remote Store Segment Read Stall** | Segment downloads from remote store timeout during search on cold/warm shards — tests searchable snapshot resilience | Target: data nodes (blob read path) | Rule 1: `{"experiment":{"type":"latency","delayMs":30000,"jitterMs":5000,"sample":0.3},"scopes":[{"type":"blob","blobs":["segments"],"operations":["read"]}],"target":"BLOB","duration_ms":300000}` <br> Rule 2: `{"experiment":{"type":"error","errorCode":500,"errorMessage":"connection reset","errorRate":0.1},"scopes":[{"type":"action","allow_globs":["indices:data/read/search*"]}],"target":"TRANSPORT","duration_ms":300000}` |
| **Fan-out Response Loss** | Search responses from one shard copy silently dropped — tests coordinator retry to replica without user-visible error | Source: specific data node (outbound responses dropped) | Rule 1: `{"experiment":{"type":"packet_drop","dropRate":0.4,"dropRequests":false,"dropResponses":true},"scopes":[{"type":"action","allow_globs":["indices:data/read/search[phase/query]"]},{"type":"node","names":["data-node-2"]}],"target":"TRANSPORT","duration_ms":180000}` |

---

## Cluster Recovery

| Template | Scenario | Injection Point | Rules |
|---|---|---|---|
| **Master Election Under Network Partition** | Cluster manager isolated + metadata blob reads fail — tests election convergence and remote state recovery | Target: specific cluster manager (isolated), All nodes (blob metadata) | Rule 1: `{"experiment":{"type":"packet_drop","dropRate":1.0,"dropRequests":true,"dropResponses":true},"scopes":[{"type":"node","roles":["cluster_manager"],"names":["cluster-manager-1"]}],"target":"TRANSPORT","duration_ms":30000}` <br> Rule 2: `{"experiment":{"type":"error","errorCode":404,"errorMessage":"NoSuchKey","errorRate":0.05},"scopes":[{"type":"blob","blobs":["metadata"],"operations":["read"]}],"target":"BLOB","duration_ms":60000}` |
| **Cluster State Publish Failure + Slow Blob Store** | State publication errors while all remote I/O is degraded — tests split-brain detection with remote state enabled | Source: cluster manager (outbound publish), All nodes (blob) | Rule 1: `{"experiment":{"type":"error","errorCode":503,"errorMessage":"cluster state publish timeout","errorRate":0.5},"scopes":[{"type":"action","allow_globs":["internal:cluster/coordination/*"]}],"target":"TRANSPORT","duration_ms":60000}` <br> Rule 2: `{"experiment":{"type":"latency","delayMs":5000,"jitterMs":2000,"sample":0.4},"scopes":[{"type":"blob","blobs":[],"operations":[]}],"target":"BLOB","duration_ms":60000}` |
| **Full Node Degradation (NIC + Disk)** | One node has transport latency + blob latency + memory pressure — tests fault detection timeout and node removal | Target: specific data node (all traffic + blob + resources) | Rule 1: `{"experiment":{"type":"latency","delayMs":1000,"jitterMs":500,"sample":0.2},"scopes":[{"type":"node","names":["data-node-3"]}],"target":"ALL","duration_ms":300000}` <br> Rule 2: `{"experiment":{"type":"memory_pressure","memoryToConsumeMB":1024,"holdDurationMs":30000},"scopes":[{"type":"node","names":["data-node-3"]}],"target":"TRANSPORT","duration_ms":30000}` |

---

## Shard Recovery

| Template | Scenario | Injection Point | Rules |
|---|---|---|---|
| **Peer Recovery Under Network Flakiness** | Shard recovery file transfers fail + transport recovery actions delayed — tests recovery retry and timeout escalation | Source: recovery-source data node (outbound file chunks) | Rule 1: `{"experiment":{"type":"error","errorCode":500,"errorMessage":"connection reset","errorRate":0.2},"scopes":[{"type":"action","allow_globs":["internal:index/shard/recovery/file_chunk"]}],"target":"TRANSPORT","duration_ms":300000}` <br> Rule 2: `{"experiment":{"type":"latency","delayMs":10000,"jitterMs":3000,"sample":0.5},"scopes":[{"type":"action","allow_globs":["internal:index/shard/recovery/*"]}],"target":"TRANSPORT","duration_ms":300000}` |
| **Remote Store Recovery With Throttled Downloads** | Segment reads from remote store throttled + blob deletes fail (orphans accumulate) — tests remote shard recovery RTO | Target: recovery-target data node (blob reads + deletes) | Rule 1: `{"experiment":{"type":"throttle","maxRequests":5,"windowMs":1000,"delayMs":5000,"errorRate":0.2,"errorMessage":"503 SlowDown"},"scopes":[{"type":"blob","blobs":["segments"],"operations":["read"]}],"target":"BLOB","duration_ms":300000}` <br> Rule 2: `{"experiment":{"type":"error","errorCode":500,"errorMessage":"InternalError","errorRate":0.5},"scopes":[{"type":"blob","operations":["delete"]}],"target":"BLOB","duration_ms":300000}` |
| **Shard Relocation During GC Storm** | Memory pressure on target node during shard move + segment upload latency — tests whether relocation completes or times out cleanly | Target: relocation-target data node (resources + blob writes) | Rule 1: `{"experiment":{"type":"memory_pressure","memoryToConsumeMB":1500,"holdDurationMs":20000},"scopes":[{"type":"node","names":["data-node-2"]}],"target":"TRANSPORT","duration_ms":30000}` <br> Rule 2: `{"experiment":{"type":"latency","delayMs":2000,"jitterMs":800,"sample":0.5},"scopes":[{"type":"blob","blobs":["segments"],"operations":["write"]}],"target":"BLOB","duration_ms":60000}` |

---

## Quick Reference

| Question | Template | Injection Point |
|---|---|---|
| Will bulk indexing lose docs if remote store is throttled? | Bulk Indexing Under Pressure | Coordinator + Data (blob) |
| Is replication durable when segments fail to upload? | Replication Lag + Segment Upload Failure | Primary data node + Data (blob) |
| Does search gracefully fall back when one data node is slow? | Search Under Partial Node Degradation | Target data node |
| What's search latency when cold segments can't be fetched? | Remote Store Segment Read Stall | Data nodes (blob) |
| How long until re-election if master is partitioned + remote state is flaky? | Master Election Under Network Partition | Cluster manager + All (blob) |
| Does the cluster detect split-brain with remote state publish degraded? | State Publish Failure + Slow Blob Store | Cluster manager (outbound) + All (blob) |
| Will peer recovery finish under intermittent transport errors? | Peer Recovery Under Network Flakiness | Source data node (outbound) |
| What's actual RTO for remote-store-based shard recovery under S3 throttling? | Remote Store Recovery With Throttled Downloads | Target data node (blob) |
