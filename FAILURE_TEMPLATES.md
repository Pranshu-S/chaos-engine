# Failure Injection Templates

## Transport Layer

| Template Name | Scenario | Experiment | Scope | Request Body |
|---|---|---|---|---|
| **Slow Write Replication** | Primary-to-replica replication delayed, tests timeout handling | `latency` | Action: `indices:data/write/bulk[s]` | `{"experiment":{"type":"latency","delayMs":2000,"jitterMs":500,"sample":0.1},"scopes":[{"type":"action","allow_globs":["indices:data/write/bulk[s]"]}],"target":"TRANSPORT","duration_ms":300000}` |
| **Zone Degradation** | One AZ experiences intermittent packet loss | `packet_drop` | Node: attributes `zone: us-east-1c` | `{"experiment":{"type":"packet_drop","dropRate":0.15,"dropRequests":true,"dropResponses":false},"scopes":[{"type":"node","attributes":{"zone":"us-east-1c"}}],"target":"TRANSPORT","duration_ms":600000}` |
| **Master Isolation** | Cluster-manager partially unreachable, triggers election | `packet_drop` | Node: roles `cluster_manager` | `{"experiment":{"type":"packet_drop","dropRate":1.0,"dropRequests":true,"dropResponses":true},"scopes":[{"type":"node","roles":["cluster_manager"]}],"target":"TRANSPORT","duration_ms":30000}` |
| **Search Latency Spike** | Data node responds slowly to search queries | `latency` | Action: `indices:data/read/search*` | `{"experiment":{"type":"latency","delayMs":5000,"jitterMs":1000,"sample":0.3},"scopes":[{"type":"action","allow_globs":["indices:data/read/search*"]}],"target":"TRANSPORT","duration_ms":120000}` |
| **Cluster State Publish Failure** | State publication errors cause split-brain detection | `error` | Action: `internal:cluster/coordination/*` | `{"experiment":{"type":"error","errorCode":503,"errorMessage":"cluster state publish timeout","errorRate":0.5},"scopes":[{"type":"action","allow_globs":["internal:cluster/coordination/*"]}],"target":"TRANSPORT","duration_ms":60000}` |
| **Shard Recovery Slowdown** | Peer recovery transfers are delayed, tests recovery timeout | `latency` | Action: `internal:index/shard/recovery/*` | `{"experiment":{"type":"latency","delayMs":10000,"jitterMs":3000,"sample":0.5},"scopes":[{"type":"action","allow_globs":["internal:index/shard/recovery/*"]}],"target":"TRANSPORT","duration_ms":300000}` |
| **Bulk Rejection Storm** | Coordinating node gets transport errors on bulk | `error` | Action: `indices:data/write/bulk` | `{"experiment":{"type":"error","errorCode":429,"errorMessage":"circuit_breaking_exception","errorRate":0.3},"scopes":[{"type":"action","allow_globs":["indices:data/write/bulk"]}],"target":"TRANSPORT","duration_ms":180000}` |
| **Data Node CPU Saturation** | One data node's generic pool is exhausted | `cpu_burn` | Node: specific name | `{"experiment":{"type":"cpu_burn","cpuUtilization":0.9,"threadCount":4,"durationMs":60000},"scopes":[{"type":"node","names":["data-node-3"]}],"target":"TRANSPORT","duration_ms":60000}` |
| **Memory Pressure GC Storm** | GC pauses on a node cause delayed responses | `memory_pressure` | Node: roles `data` | `{"experiment":{"type":"memory_pressure","memoryToConsumeMB":1024,"holdDurationMs":30000},"scopes":[{"type":"node","roles":["data"]}],"target":"TRANSPORT","duration_ms":30000}` |
| **Snapshot Transfer Failure** | Snapshot file transfer between nodes fails intermittently | `error` | Action: `internal:index/shard/recovery/file_chunk` | `{"experiment":{"type":"error","errorCode":500,"errorMessage":"connection reset","errorRate":0.2},"scopes":[{"type":"action","allow_globs":["internal:index/shard/recovery/file_chunk"]}],"target":"TRANSPORT","duration_ms":300000}` |

---

## Blob Store Layer

| Template Name | Scenario | Experiment | Scope | Request Body |
|---|---|---|---|---|
| **S3 SlowDown (Rate Limit)** | S3 returns 503 SlowDown on burst traffic | `throttle` | Blob: all, operation: write | `{"experiment":{"type":"throttle","maxRequests":10,"windowMs":1000,"delayMs":3000,"errorRate":0.3,"errorMessage":"503 SlowDown"},"scopes":[{"type":"blob","operations":["write"]}],"target":"BLOB","duration_ms":300000}` |
| **Segment Upload Failure** | Remote store segment uploads fail intermittently | `error` | Blob: segments, operation: write | `{"experiment":{"type":"error","errorCode":500,"errorMessage":"InternalError","errorRate":0.1},"scopes":[{"type":"blob","blobs":["segments"],"operations":["write"]}],"target":"BLOB","duration_ms":600000}` |
| **Translog Upload Latency** | Remote translog uploads are slow (simulates cross-region) | `latency` | Blob: translog, operation: write | `{"experiment":{"type":"latency","delayMs":2000,"jitterMs":800,"sample":0.5},"scopes":[{"type":"blob","blobs":["translog"],"operations":["write"]}],"target":"BLOB","duration_ms":300000}` |
| **Snapshot Restore Read Failure** | Blob reads fail during snapshot restore | `packet_drop` | Blob: all, operation: read | `{"experiment":{"type":"packet_drop","dropRate":0.2,"dropRequests":true,"dropResponses":false},"scopes":[{"type":"blob","operations":["read"]}],"target":"BLOB","duration_ms":180000}` |
| **Metadata File Corruption** | Cluster metadata blob reads fail (split-brain-like for remote state) | `error` | Blob: metadata, operation: read | `{"experiment":{"type":"error","errorCode":404,"errorMessage":"NoSuchKey","errorRate":0.05},"scopes":[{"type":"blob","blobs":["metadata"],"operations":["read"]}],"target":"BLOB","duration_ms":120000}` |
| **Delete Failure (Orphaned Blobs)** | Blob deletes fail, causing storage leak | `error` | Blob: all, operation: delete | `{"experiment":{"type":"error","errorCode":500,"errorMessage":"InternalError","errorRate":0.5},"scopes":[{"type":"blob","operations":["delete"]}],"target":"BLOB","duration_ms":600000}` |
| **Full Remote Store Slowdown** | All remote store I/O degraded (AZ network saturation) | `latency` | Blob: all, all ops | `{"experiment":{"type":"latency","delayMs":5000,"jitterMs":2000,"sample":0.4},"scopes":[{"type":"blob","blobs":[],"operations":[]}],"target":"BLOB","duration_ms":300000}` |
| **Segment Download Timeout** | Shard recovery from remote store stalls on segment read | `latency` | Blob: segments, operation: read | `{"experiment":{"type":"latency","delayMs":30000,"jitterMs":5000,"sample":0.3},"scopes":[{"type":"blob","blobs":["segments"],"operations":["read"]}],"target":"BLOB","duration_ms":300000}` |
| **Burst Write CPU Saturation** | High CPU during segment upload competes with indexing | `cpu_burn` | Blob: segments, operation: write | `{"experiment":{"type":"cpu_burn","cpuUtilization":0.8,"threadCount":3,"durationMs":45000},"scopes":[{"type":"blob","blobs":["segments"],"operations":["write"]}],"target":"BLOB","duration_ms":45000}` |
| **Memory Pressure During Restore** | GC pressure during snapshot restore causes OOM-adjacent behavior | `memory_pressure` | Blob: all, operation: read | `{"experiment":{"type":"memory_pressure","memoryToConsumeMB":1500,"holdDurationMs":20000},"scopes":[{"type":"blob","operations":["read"]}],"target":"BLOB","duration_ms":20000}` |

---

## Combined (Target: ALL)

| Template Name | Scenario | Experiment | Scope | Request Body |
|---|---|---|---|---|
| **Full Node Degradation** | Simulate a node with degraded NIC + disk | `latency` | Node + Blob | `{"experiment":{"type":"latency","delayMs":1000,"jitterMs":500,"sample":0.2},"scopes":[{"type":"node","names":["data-node-2"]}],"target":"ALL","duration_ms":300000}` |
| **Chaos Canary (Low-Rate)** | Always-on low-frequency error injection for continuous validation | `error` | Action: all writes | `{"experiment":{"type":"error","errorCode":503,"errorMessage":"chaos canary","errorRate":0.001},"scopes":[{"type":"action","allow_globs":["indices:data/write/*"]}],"target":"ALL","duration_ms":86400000}` |

---

## Quick Reference: Which Template for Which Question

| Question You're Answering | Template |
|---|---|
| Will my client retry correctly on bulk failures? | Bulk Rejection Storm |
| How long until master re-election after partition? | Master Isolation |
| Does remote store handle S3 throttling without data loss? | S3 SlowDown |
| What's actual RTO when a data node goes slow? | Zone Degradation |
| Do searches degrade gracefully or timeout? | Search Latency Spike |
| Will shard recovery complete under flaky network? | Shard Recovery Slowdown |
| Does translog remote upload handle latency? | Translog Upload Latency |
| Are orphaned segments cleaned up after upload failure? | Segment Upload Failure |
| What happens to cluster state with partial connectivity? | Cluster State Publish Failure |
| Can snapshot restore survive intermittent read errors? | Snapshot Restore Read Failure |
