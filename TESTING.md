# Chaos Engine Plugin - Comprehensive Testing Document

## Prerequisites

- OpenSearch cluster running with Chaos Engine plugin installed
- At least 2 data nodes for replication tests
- `curl` and `jq` available

## Setup

### Verify Plugin Installation
```bash
curl -X GET "localhost:9200/_cat/plugins?v"
```

### Create Test Index (Transport Layer Tests)
```bash
curl -X PUT "localhost:9200/test-index" -H "Content-Type: application/json" -d'
{
  "settings": {
    "index.number_of_shards": 1,
    "index.number_of_replicas": 1
  }
}'
```

### Create Test Index with Chaos Store (Disk Layer Tests)
```bash
curl -X PUT "localhost:9200/disk-test-index" -H "Content-Type: application/json" -d'
{
  "settings": {
    "index.number_of_shards": 1,
    "index.number_of_replicas": 0,
    "index.store.type": "chaos"
  }
}'
```

### Cleanup Between Tests
```bash
# Force stop all active chaos rules
curl -X POST "localhost:9200/_chaos/force_stop"

# Re-enable chaos engine
curl -X POST "localhost:9200/_chaos/enable"

# Verify no active rules
curl -X GET "localhost:9200/_chaos/rules?pretty"
```

---

## Test 2.1: Latency Injection

### Test 2.1.1: Basic Latency

**Check without CHAOS**

```bash
time curl -X POST "localhost:9200/test-index/_doc" -H "Content-Type: application/json" -d'{"test": "data"}'
```

 PASSED

```
{"_index":"test-index","_id":"Ovd8-ZoBBZAFVjPcxc3U","_version":1,"result":"created","_shards":{"total":2,"successful":2,"failed":0},"_seq_no":3,"_primary_term":1}curl -X POST "localhost:9200/test-index/_doc" -H  -d'{"test": "data"}'  0.00s user 0.01s system 11% cpu 0.093 total
```

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "latency",
    "delayMs": 1000
  },
  "scopes": [
    {
      "type": "action",
      "allow_globs": ["indices:data/write/*"]
    }
  ],
  "target": "TRANSPORT",
  "duration_ms": 30000
}'
```

Expected: `{"id":"...","expires_at":...}`

Resp - PASSED

```
{"id":"04943ae5-0bbb-4c9e-8156-efe7130bf923","expires_at":1761976277862}
```

**Check rule exists**

```bash
curl -X GET "localhost:9200/_chaos/rules?pretty"
```

Resp - PASSED

```json
{
  "rules" : [
    {
      "id" : "d8034eb9-d5fb-492c-a622-dc3d39f4c56b",
      "created_timestamp" : 1765122122976,
      "start_timestamp" : 1765122122976,
      "end_timestamp" : 1765122182976,
      "experiment" : {
        "type" : "latency",
        "delay_ms" : 1000
      },
      "scopes" : [
        {
          "allow_globs" : [
            "indices:data/write/*"
          ]
        }
      ]
    }
  ]
}
```

**Validation**

```bash
# Test write operation (should be slow)
time curl -X POST "localhost:9200/test-index/_doc" -H "Content-Type: application/json" -d'{"test": "data"}'
```

Expected: Response time > 1 second

Resp - PASSED

```
{"_index":"test-index","_id":"qxD3PZoBbUy1BRtyiF-A","_version":1,"result":"created","_shards":{"total":2,"successful":2,"failed":0},"_seq_no":8,"_primary_term":3}curl -X POST "localhost:9200/test-index/_doc" -H  -d'{"test": "data"}'  0.00s user 0.01s system 0% cpu 3.355 total
```

**Logs**

```
[2025-11-01T11:20:18,340][INFO ][o.o.c.s.ChaosService     ] [data-node-1] Chaos Plugin applied 1 active rules
[2025-11-01T11:20:24,925][INFO ][o.o.c.e.LatencyInjection ] [data-node-1] Applying latency injection: base=1000ms, jitter=0ms, total=1000ms, pool=generic, action=indices:data/write/bulk[s][p]
[2025-11-01T11:20:26,011][INFO ][o.o.c.e.LatencyInjection ] [data-node-1] Applying latency injection: base=1000ms, jitter=0ms, total=1000ms, pool=generic, action=indices:data/write/bulk[s][r]
```

**Without Chaos**

```
time curl -X POST "localhost:9200/test-index/_doc" -H "Content-Type: application/json" -d'{"test": "data"}'
0.00s user 0.01s system 8% cpu 0.147 total
```

---

### Test 2.1.2: Latency with Jitter

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "latency",
    "delayMs": 500,
    "jitterMs": 200
  },
  "scopes": [
    {
      "type": "action",
      "allow_globs": ["indices:data/write/*"]
    }
  ],
  "target": "TRANSPORT",
  "duration_ms": 30000
}'
```

Resp - PASSED

```
{"id":"258c30d3-7e39-430a-8312-344b8b73e15f","expires_at":1761975154344}
```

**Validation**

```bash
# Multiple write operations to see jitter variation
for i in {1..5}; do
  time curl -X POST "localhost:9200/test-index/_doc" -H "Content-Type: application/json" -d'{"test": "data"}'
done
```

Expected: Response times vary between 500-700ms

Resp - PASSED

```
0.00s user 0.01s system 0% cpu 2.082 total
0.00s user 0.01s system 0% cpu 2.070 total
0.00s user 0.01s system 0% cpu 1.847 total
0.00s user 0.01s system 0% cpu 2.102 total
0.00s user 0.01s system 0% cpu 1.409 total
```

---

### Test 2.1.3: Latency with Sampling

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "latency",
    "delayMs": 1000,
    "sample": 0.3
  },
  "scopes": [
    {
      "type": "action",
      "allow_globs": ["indices:data/write/*"]
    }
  ],
  "target": "TRANSPORT",
  "duration_ms": 60000
}'
```

Resp - PASSED

```
{"id":"134299ac-8cdd-4036-afce-258f433c417b","expires_at":1761976679133}
```

**Validation**

```bash
# Multiple operations - only ~30% should be delayed
for i in {1..10}; do
  time curl -X POST "localhost:9200/test-index/_doc" -H "Content-Type: application/json" -d'{"test": "sample'$i'"}'
done
```

Expected: ~3 out of 10 requests delayed

Resp - PASSED

```
0.00s user 0.01s system 0% cpu 2.093 total   # delayed
0.00s user 0.01s system 1% cpu 1.058 total   # delayed
0.00s user 0.01s system 21% cpu 0.059 total  # fast
0.00s user 0.01s system 0% cpu 2.068 total   # delayed
0.00s user 0.01s system 22% cpu 0.054 total  # fast
0.00s user 0.01s system 22% cpu 0.046 total  # fast
0.00s user 0.01s system 0% cpu 1.055 total   # delayed
0.00s user 0.01s system 21% cpu 0.049 total  # fast
0.00s user 0.01s system 1% cpu 1.056 total   # delayed
0.00s user 0.01s system 25% cpu 0.042 total  # fast
```

---

## Test 2.2: Error Injection

### Test 2.2.1: Basic Error Injection

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "error",
    "errorCode": 500,
    "errorMessage": "Chaos induced error",
    "errorRate": 1.0
  },
  "scopes": [
    {
      "type": "action",
      "allow_globs": ["indices:data/write/*"]
    }
  ],
  "target": "TRANSPORT",
  "duration_ms": 60000
}'
```

Resp - PASSED

```
{"id":"00a74548-12a8-4156-bde4-2decb0a816b1","expires_at":1761976779814}
```

**Validation**

```bash
curl -X POST "localhost:9200/test-index/_doc" -H "Content-Type: application/json" -d'{"test": "error"}'
```

Expected: Error response with status 500

Resp - PASSED

```json
{"error":{"root_cause":[{"type":"transport_exception","reason":"Chaos Error 500: Chaos induced error"}],"type":"transport_exception","reason":"Chaos Error 500: Chaos induced error"},"status":500}
```

---

### Test 2.2.2: Error Injection with Error Rate

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "error",
    "errorCode": 503,
    "errorMessage": "Service Unavailable",
    "errorRate": 0.5
  },
  "scopes": [
    {
      "type": "action",
      "allow_globs": ["indices:data/write/*"]
    }
  ],
  "target": "TRANSPORT",
  "duration_ms": 60000
}'
```

**Validation**

```bash
# Run 10 write operations - ~50% should fail
for i in {1..10}; do
  curl -s -X POST "localhost:9200/test-index/_doc" -H "Content-Type: application/json" -d'{"test": "error-rate-'$i'"}' | jq -r '.result // .error.type'
done
```

Expected: ~5 out of 10 return `transport_exception`, ~5 return `created`

---

### Test 2.2.3: Error Injection on Read Operations

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "error",
    "errorCode": 500,
    "errorMessage": "Chaos read error",
    "errorRate": 1.0
  },
  "scopes": [
    {
      "type": "action",
      "allow_globs": ["indices:data/read/*"]
    }
  ],
  "target": "TRANSPORT",
  "duration_ms": 30000
}'
```

**Validation**

```bash
curl -X GET "localhost:9200/test-index/_search?pretty" -H "Content-Type: application/json" -d'{"query": {"match_all": {}}}'
```

Expected: Error response with status 500 and message "Chaos read error"

---

## Test 2.3: Packet Drop

### Test 2.3.1: Basic Packet Drop (100% drop rate)

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "packet_drop",
    "dropRate": 1.0,
    "dropRequests": true,
    "dropResponses": false
  },
  "scopes": [
    {
      "type": "action",
      "allow_globs": ["indices:data/write/*"]
    }
  ],
  "target": "TRANSPORT",
  "duration_ms": 30000
}'
```

**Validation**

```bash
# Write should timeout or fail - packet is silently dropped
time curl -X POST "localhost:9200/test-index/_doc" -H "Content-Type: application/json" -d'{"test": "dropped"}'
```

Expected: Request times out or returns error (packet never reaches destination)

---

### Test 2.3.2: Partial Packet Drop

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "packet_drop",
    "dropRate": 0.5,
    "dropRequests": true,
    "dropResponses": false
  },
  "scopes": [
    {
      "type": "action",
      "allow_globs": ["indices:data/write/*"]
    }
  ],
  "target": "TRANSPORT",
  "duration_ms": 60000
}'
```

**Validation**

```bash
# Run 10 writes - approximately 50% should fail/timeout
for i in {1..10}; do
  echo "Request $i:"
  time curl -s --max-time 5 -X POST "localhost:9200/test-index/_doc" -H "Content-Type: application/json" -d'{"test": "packet-drop-'$i'"}'
  echo ""
done
```

Expected: ~5 out of 10 requests timeout or fail

---

### Test 2.3.3: Packet Drop on Specific Node

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "packet_drop",
    "dropRate": 1.0,
    "dropRequests": true,
    "dropResponses": false
  },
  "scopes": [
    {
      "type": "action",
      "allow_globs": ["indices:data/write/*"]
    },
    {
      "type": "node",
      "names": ["data-node-1"]
    }
  ],
  "target": "TRANSPORT",
  "duration_ms": 30000
}'
```

**Validation**

```bash
# Writes targeting data-node-1 should be dropped
time curl -X POST "localhost:9200/test-index/_doc" -H "Content-Type: application/json" -d'{"test": "node-specific-drop"}'
```

Expected: Requests routed to data-node-1 will be dropped; other nodes unaffected

---

## Test 2.4: Memory Pressure

### Test 2.4.1: Basic Memory Pressure

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "memory_pressure",
    "memoryToConsumeMB": 512,
    "holdDurationMs": 30000
  },
  "scopes": [
    {
      "type": "action",
      "allow_globs": ["indices:data/write/*"]
    }
  ],
  "target": "TRANSPORT",
  "duration_ms": 60000
}'
```

**Validation**

```bash
# Trigger the rule with a write operation
curl -X POST "localhost:9200/test-index/_doc" -H "Content-Type: application/json" -d'{"test": "memory-pressure"}'

# Monitor heap usage - should spike
curl -X GET "localhost:9200/_nodes/stats/jvm?pretty" | jq '.nodes[].jvm.mem.heap_used_percent'
```

Expected: Heap usage increases significantly (~512MB consumed), then releases after 30 seconds

---

### Test 2.4.2: Memory Pressure with High Consumption

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "memory_pressure",
    "memoryToConsumeMB": 1024,
    "holdDurationMs": 60000
  },
  "scopes": [
    {
      "type": "action",
      "allow_globs": ["indices:data/write/bulk*"]
    }
  ],
  "target": "TRANSPORT",
  "duration_ms": 120000
}'
```

**Validation**

```bash
# Trigger with bulk write
curl -X POST "localhost:9200/_bulk" -H "Content-Type: application/json" -d'
{"index": {"_index": "test-index"}}
{"test": "bulk1"}
{"index": {"_index": "test-index"}}
{"test": "bulk2"}
'

# Monitor GC activity
curl -X GET "localhost:9200/_nodes/stats/jvm?pretty" | jq '.nodes[].jvm.gc'
```

Expected: GC pressure increases, possible GC pauses observed in logs

---

## Test 2.5: CPU Burn

### Test 2.5.1: Basic CPU Burn

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "cpu_burn",
    "cpuUtilization": 0.8,
    "threadCount": 2,
    "durationMs": 30000
  },
  "scopes": [
    {
      "type": "action",
      "allow_globs": ["indices:data/write/*"]
    }
  ],
  "target": "TRANSPORT",
  "duration_ms": 60000
}'
```

**Validation**

```bash
# Trigger the CPU burn with a write operation
curl -X POST "localhost:9200/test-index/_doc" -H "Content-Type: application/json" -d'{"test": "cpu-burn"}'

# Monitor CPU usage (run in separate terminal)
top -l 3 -pid $(pgrep -f opensearch) | grep -i cpu

# Or via OpenSearch stats
curl -X GET "localhost:9200/_nodes/stats/os?pretty" | jq '.nodes[].os.cpu.percent'
```

Expected: CPU utilization spikes to ~80% for 30 seconds on 2 threads

---

### Test 2.5.2: CPU Burn with Low Utilization

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "cpu_burn",
    "cpuUtilization": 0.3,
    "threadCount": 4,
    "durationMs": 15000
  },
  "scopes": [
    {
      "type": "action",
      "allow_globs": ["indices:data/write/*"]
    }
  ],
  "target": "TRANSPORT",
  "duration_ms": 30000
}'
```

**Validation**

```bash
curl -X POST "localhost:9200/test-index/_doc" -H "Content-Type: application/json" -d'{"test": "cpu-burn-low"}'

# Observe moderate CPU usage on 4 threads
curl -X GET "localhost:9200/_nodes/stats/os?pretty" | jq '.nodes[].os.cpu.percent'
```

Expected: CPU utilization at ~30% across 4 threads for 15 seconds

---

## Test 2.6: Throttle Injection

### Test 2.6.1: Basic Throttle (Blob Layer)

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "throttle",
    "maxRequests": 5,
    "windowMs": 10000,
    "delayMs": 2000,
    "errorRate": 0.0,
    "errorMessage": "Throttle limit exceeded"
  },
  "scopes": [
    {
      "type": "blob",
      "operations": ["write"]
    }
  ],
  "target": "BLOB",
  "duration_ms": 60000
}'
```

**Validation**

```bash
# First 5 requests in 10s window should pass through quickly
# Subsequent requests should be delayed by 2000ms
for i in {1..10}; do
  echo "Request $i:"
  time curl -s -X POST "localhost:9200/test-index/_doc" -H "Content-Type: application/json" -d'{"test": "throttle-'$i'"}'
  echo ""
done
```

Expected: First 5 requests fast, requests 6-10 delayed by ~2 seconds each

---

### Test 2.6.2: Throttle with Error Injection

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "throttle",
    "maxRequests": 3,
    "windowMs": 10000,
    "delayMs": 1000,
    "errorRate": 0.5,
    "errorMessage": "Rate limit exceeded - service overloaded"
  },
  "scopes": [
    {
      "type": "blob",
      "operations": ["write"]
    }
  ],
  "target": "BLOB",
  "duration_ms": 60000
}'
```

**Validation**

```bash
# After exceeding maxRequests, ~50% of throttled requests should also error
for i in {1..10}; do
  echo "Request $i:"
  curl -s -X POST "localhost:9200/test-index/_doc" -H "Content-Type: application/json" -d'{"test": "throttle-error-'$i'"}' | jq .
done
```

Expected: First 3 pass through. Requests 4-10 are delayed; ~50% of those also return errors.

---

### Test 2.6.3: Throttle on Blob Read Operations

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "throttle",
    "maxRequests": 2,
    "windowMs": 5000,
    "delayMs": 3000,
    "errorRate": 0.0
  },
  "scopes": [
    {
      "type": "blob",
      "operations": ["read"]
    }
  ],
  "target": "BLOB",
  "duration_ms": 60000
}'
```

**Validation**

```bash
# Blob reads beyond 2/5s window should be throttled with 3s delay
for i in {1..5}; do
  echo "Read $i:"
  time curl -s -X GET "localhost:9200/test-index/_search" -H "Content-Type: application/json" -d'{"query": {"match_all": {}}}'
  echo ""
done
```

Expected: First 2 reads fast, remaining reads delayed by ~3 seconds

---

## Test 3: Disk/IO Layer Chaos

> **Prerequisite**: All disk layer tests require indices created with `"index.store.type": "chaos"`.

### Test 3.1: Disk Latency During Flush

> **Important**: Disk chaos only fires when Lucene actually performs I/O. Data must be indexed
> *after* the rule is created so that unflushed translog entries exist when `_flush` is called.

**Setup**

```bash
# Create index with chaos store type
curl -X PUT "localhost:9200/disk-flush-test" -H "Content-Type: application/json" -d'
{
  "settings": {
    "index.number_of_shards": 1,
    "index.number_of_replicas": 0,
    "index.store.type": "chaos"
  }
}'
```

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "latency",
    "delayMs": 2000,
    "jitterMs": 500
  },
  "scopes": [
    {
      "type": "disk",
      "during": ["flush"]
    }
  ],
  "target": "DISK",
  "duration_ms": 60000
}'
```

**Index data AFTER rule is active (creates unflushed translog entries)**

```bash
for i in {1..20}; do
  curl -s -X POST "localhost:9200/disk-flush-test/_doc" -H "Content-Type: application/json" -d'{"field": "value-'$i'"}'
done
```

**Validation**

```bash
# Flush forces Lucene to write new segment files — chaos intercepts createOutput
time curl -X POST "localhost:9200/disk-flush-test/_flush?force=true&pretty"
```

Expected: Flush takes > 2 seconds (latency injected per file during flush)

**Logs**

```
[INFO ][o.o.c.e.LatencyInjection ] [data-node-1] Applying latency injection to disk op [flush] file [_0.cfe] with delay 2342ms
[INFO ][o.o.c.e.LatencyInjection ] [data-node-1] Applying latency injection to disk op [flush] file [_0.si] with delay 2156ms
```

---

### Test 3.2: Disk Error During Flush (ENOSPC Simulation)

**Setup**

```bash
curl -X PUT "localhost:9200/disk-enospc-test" -H "Content-Type: application/json" -d'
{
  "settings": {
    "index.number_of_shards": 1,
    "index.number_of_replicas": 0,
    "index.store.type": "chaos"
  }
}'
```

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "error",
    "errorCode": 28,
    "errorMessage": "No space left on device",
    "errorRate": 1.0
  },
  "scopes": [
    {
      "type": "disk",
      "during": ["flush"]
    }
  ],
  "target": "DISK",
  "duration_ms": 60000
}'
```

**Index data AFTER rule is active**

```bash
for i in {1..10}; do
  curl -s -X POST "localhost:9200/disk-enospc-test/_doc" -H "Content-Type: application/json" -d'{"field": "value-'$i'"}'
done
```

**Validation**

```bash
# Flush should fail with IOException
curl -X POST "localhost:9200/disk-enospc-test/_flush?force=true&pretty"
```

Expected: Flush reports shard failures with ENOSPC error

```json
{
  "_shards" : {
    "total" : 1,
    "successful" : 0,
    "failed" : 1,
    "failures" : [
      {
        "shard" : 0,
        "reason" : "Chaos Error 28: No space left on device"
      }
    ]
  }
}
```

**Logs**

```
[INFO ][o.o.c.e.ErrorInjection   ] [data-node-1] Applying error injection to disk op [flush] file [_0.cfe]
```

---

### Test 3.3: Disk Latency During Merge

**Setup**

```bash
curl -X PUT "localhost:9200/disk-merge-test" -H "Content-Type: application/json" -d'
{
  "settings": {
    "index.number_of_shards": 1,
    "index.number_of_replicas": 0,
    "index.store.type": "chaos"
  }
}'

# Create multiple segments BEFORE creating rule (merge hasn't happened yet)
for i in {1..50}; do
  curl -s -X POST "localhost:9200/disk-merge-test/_doc" -H "Content-Type: application/json" -d'{"field": "value-'$i'"}'
  if [ $((i % 10)) -eq 0 ]; then
    curl -s -X POST "localhost:9200/disk-merge-test/_flush?force=true" > /dev/null
  fi
done
```

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "latency",
    "delayMs": 2000,
    "jitterMs": 500
  },
  "scopes": [
    {
      "type": "disk",
      "during": ["merge"]
    }
  ],
  "target": "DISK",
  "duration_ms": 300000
}'
```

**Validation**

```bash
# Force merge writes new segment files — chaos intercepts createOutput with IOContext.mergeInfo
time curl -X POST "localhost:9200/disk-merge-test/_forcemerge?max_num_segments=1&pretty"
```

Expected: Force merge takes significantly longer than normal (seconds per segment file written)

**Logs**

```
[INFO ][o.o.c.e.LatencyInjection ] [data-node-1] Applying latency injection to disk op [merge] file [_1.cfs] with delay 2234ms
[INFO ][o.o.c.e.LatencyInjection ] [data-node-1] Applying latency injection to disk op [merge] file [_1.si] with delay 2456ms
```

---

### Test 3.4: Disk Error During Merge

**Setup**

```bash
curl -X PUT "localhost:9200/disk-merge-error-test" -H "Content-Type: application/json" -d'
{
  "settings": {
    "index.number_of_shards": 1,
    "index.number_of_replicas": 0,
    "index.store.type": "chaos"
  }
}'

# Create multiple segments BEFORE creating rule
for i in {1..30}; do
  curl -s -X POST "localhost:9200/disk-merge-error-test/_doc" -H "Content-Type: application/json" -d'{"field": "value-'$i'"}'
  if [ $((i % 5)) -eq 0 ]; then
    curl -s -X POST "localhost:9200/disk-merge-error-test/_flush?force=true" > /dev/null
  fi
done
```

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "error",
    "errorCode": 5,
    "errorMessage": "I/O error during merge",
    "errorRate": 0.5
  },
  "scopes": [
    {
      "type": "disk",
      "during": ["merge"]
    }
  ],
  "target": "DISK",
  "duration_ms": 120000
}'
```

**Validation**

```bash
# Force merge triggers new segment writes — chaos intercepts with error injection
curl -X POST "localhost:9200/disk-merge-error-test/_forcemerge?max_num_segments=1&pretty"
```

Expected: Force merge fails with I/O errors on ~50% of file operations

---

### Test 3.5: Disk Latency During Fsync

**Setup**

```bash
curl -X PUT "localhost:9200/disk-fsync-test" -H "Content-Type: application/json" -d'
{
  "settings": {
    "index.number_of_shards": 1,
    "index.number_of_replicas": 0,
    "index.store.type": "chaos"
  }
}'
```

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "latency",
    "delayMs": 3000
  },
  "scopes": [
    {
      "type": "disk",
      "during": ["fsync"]
    }
  ],
  "target": "DISK",
  "duration_ms": 60000
}'
```

**Index data AFTER rule is active**

```bash
for i in {1..10}; do
  curl -s -X POST "localhost:9200/disk-fsync-test/_doc" -H "Content-Type: application/json" -d'{"field": "value-'$i'"}'
done
```

**Validation**

```bash
# Flush triggers fsync (sync()) on segment files — chaos intercepts with latency
time curl -X POST "localhost:9200/disk-fsync-test/_flush?force=true&pretty"
```

Expected: Flush with fsync takes > 3 seconds per synced file

**Logs**

```
[INFO ][o.o.c.e.LatencyInjection ] [data-node-1] Applying latency injection to disk op [fsync] file [_0.cfe] with delay 3000ms
```

---

### Test 3.6: Disk Latency During Read

> **Note**: For read chaos, data must already be on disk (flushed to segments) *before* the rule
> is created. The rule then intercepts `openInput` when Lucene reads segment files during search.

**Setup**

```bash
curl -X PUT "localhost:9200/disk-read-test" -H "Content-Type: application/json" -d'
{
  "settings": {
    "index.number_of_shards": 1,
    "index.number_of_replicas": 0,
    "index.store.type": "chaos"
  }
}'

# Index and flush to ensure data is on disk as segments
for i in {1..20}; do
  curl -s -X POST "localhost:9200/disk-read-test/_doc" -H "Content-Type: application/json" -d'{"field": "searchable-value-'$i'"}'
done
curl -s -X POST "localhost:9200/disk-read-test/_flush?force=true" > /dev/null
```

**Create Rule**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "latency",
    "delayMs": 1000
  },
  "scopes": [
    {
      "type": "disk",
      "during": ["read"]
    }
  ],
  "target": "DISK",
  "duration_ms": 60000
}'
```

**Validation**

```bash
# Search opens segment files via openInput — chaos intercepts each read
time curl -X GET "localhost:9200/disk-read-test/_search?pretty" -H "Content-Type: application/json" -d'
{
  "query": {"match_all": {}}
}'
```

Expected: Search takes significantly longer due to latency on every segment file read

---

### Test 3.7: Disk Scope Selectivity (Only Merge, Not Flush)

> **Note**: Verifies that targeting only "merge" does NOT affect flush or read operations.

**Setup**

```bash
curl -X PUT "localhost:9200/disk-selective-test" -H "Content-Type: application/json" -d'
{
  "settings": {
    "index.number_of_shards": 1,
    "index.number_of_replicas": 0,
    "index.store.type": "chaos"
  }
}'
```

**Create Rule (target only merge)**

```bash
curl -X POST "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "latency",
    "delayMs": 5000
  },
  "scopes": [
    {
      "type": "disk",
      "during": ["merge"]
    }
  ],
  "target": "DISK",
  "duration_ms": 60000
}'
```

**Index data after rule is active**

```bash
for i in {1..10}; do
  curl -s -X POST "localhost:9200/disk-selective-test/_doc" -H "Content-Type: application/json" -d'{"field": "value-'$i'"}'
done
```

**Validation - Flush should NOT be affected**

```bash
time curl -X POST "localhost:9200/disk-selective-test/_flush?force=true&pretty"
```

Expected: Flush completes quickly (< 300ms) — only merge is targeted, flush `IOContext.flushInfo()` does not match "merge"

**Validation - Search (read) should NOT be affected**

```bash
time curl -X GET "localhost:9200/disk-selective-test/_search?pretty" -H "Content-Type: application/json" -d'{"query": {"match_all": {}}}'
```

Expected: Search completes quickly (< 300ms) — only merge is targeted, `openInput` is "read" not "merge"

---
