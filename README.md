# Chaos Engine for OpenSearch

A comprehensive chaos engineering plugin for OpenSearch that enables controlled fault injection to test system resilience and reliability.

## Features

- **Multiple Chaos Experiments**: Latency, errors, packet drops, memory pressure, CPU burn, response corruption
- **Transport Tracing**: Capture and visualize node-to-node communication patterns
- **Flexible Scoping**: Target specific nodes, actions, directions, or indices
- **REST API Management**: Create, list, delete, and force-stop chaos rules
- **Production Safety**: Circuit breakers and emergency stop mechanisms
- **Cluster State Integration**: Distributed chaos rules and traces across all nodes


## Table of Contents

1. [Installation](#installation)
2. [Chaos Experiments](#chaos-experiments)
3. [Transport Tracing](#transport-tracing)
4. [Scoping Rules](#scoping-rules)
5. [API Reference](#api-reference)
6. [Examples](#examples)
7. [Safety Features](#safety-features)

## Installation

```bash
# Build the plugin
./gradlew build

# Install on OpenSearch
bin/opensearch-plugin install file:///path/to/chaos-engine.zip

# Restart OpenSearch
```

## Chaos Experiments

### Latency Injection
Introduces artificial delays into transport requests.

```json
{
  "type": "latency",
  "delayMs": 500,
  "jitterMs": 100,
  "sample": 0.1,
  "threadPoolName": "generic"
}
```

### Error Injection
Injects transport-level errors with configurable codes.

```json
{
  "type": "error",
  "errorCode": 500,
  "errorMessage": "Chaos induced error",
  "errorRate": 0.05
}
```

### Packet Drop
Simulates network packet loss.

```json
{
  "type": "packet_drop",
  "dropRate": 0.1,
  "dropRequests": true,
  "dropResponses": false
}
```

### Memory Pressure
Consumes heap memory to trigger GC pressure.

```json
{
  "type": "memory_pressure",
  "memoryToConsumeMB": 512,
  "holdDurationMs": 30000
}
```

### CPU Burn
Consumes CPU cycles with configurable utilization.

```json
{
  "type": "cpu_burn",
  "cpuUtilization": 0.8,
  "threadCount": 2,
  "durationMs": 60000
}
```

### Response Corruption
Corrupts response data to test error handling.

```json
{
  "type": "response_corruption",
  "corruptionRate": 0.05,
  "type": "random_bytes"
}
```

## Transport Tracing

Capture and visualize transport layer communication between cluster nodes.

### Start Trace
```bash
curl -X POST "localhost:9200/_chaos/trace/start?name=my-trace&duration_ms=30000"
```

### List Traces
```bash
curl -X GET "localhost:9200/_chaos/trace/list"
```

### Get Trace Data
```bash
# JSON format
curl -X GET "localhost:9200/_chaos/trace/{request_id}"

# SVG visualization
curl -X GET "localhost:9200/_chaos/trace/{request_id}/svg" > trace.svg
```

### Trace Features
- **Single Active Trace**: Only one trace can run at a time
- **Automatic Lifecycle**: Traces stop after duration and expire after 5 minutes
- **Node Communication**: Captures all inter-node transport requests
- **Visual Timeline**: SVG sequence diagrams showing communication flow
- **Success/Error Tracking**: Records timing and failure information

## Scoping Rules

### Node Scope
Target specific nodes by ID, name, role, or attributes.

```json
{
  "type": "node",
  "ids": ["node-1", "node-2"],
  "names": ["data-node-*"],
  "roles": ["data", "master"],
  "attributes": {"zone": "us-west-1a"}
}
```

### Action Scope
Target specific transport actions using glob patterns.

```json
{
  "type": "action",
  "allow_globs": ["indices:data/write/*", "cluster:*"]
}
```

### Direction Scope
Target inbound or outbound traffic.

```json
{
  "type": "direction",
  "direction": "outbound"
}
```

### Index Scope
Target specific indices using glob patterns — the most natural unit of work for OpenSearch users.

```json
{
  "type": "index",
  "names": ["logs-*", "metrics-*"]
}
```

### Disk Scope
Target specific disk I/O operations (merge, flush, fsync, read). Requires indices created with `"index.store.type": "chaos"`.

```json
{
  "type": "disk",
  "during": ["merge", "flush"]
}
```

## Disk/IO Layer Interception

Inject faults at the Lucene directory level using `IndexStorePlugin.DirectoryFactory` to wrap directories with a fault-injecting `FilterDirectory`. This enables experiments during:

- **merge** — IOException mid-segment-write, latency simulating slow disk
- **flush** — ENOSPC simulation, fsync failures
- **fsync** — Latency or failure on durable writes
- **read** — Slow I/O, corruption simulation on segment reads

### Setup
Create indices with the chaos store type:
```bash
curl -X PUT "localhost:9200/my-index" -H "Content-Type: application/json" -d'
{
  "settings": {
    "index.store.type": "chaos"
  }
}'
```

### Example: ENOSPC During Flush
```bash
curl -X PUT "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "error",
    "errorCode": 28,
    "errorMessage": "No space left on device",
    "errorRate": 0.3
  },
  "scopes": [
    {"type": "disk", "during": ["flush"]}
  ],
  "target": "DISK",
  "duration_ms": 300000
}'
```

### Example: Slow Merge I/O
```bash
curl -X PUT "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "experiment": {
    "type": "latency",
    "delayMs": 2000,
    "jitterMs": 500
  },
  "scopes": [
    {"type": "disk", "during": ["merge"]}
  ],
  "target": "DISK",
  "duration_ms": 600000
}'
```

## API Reference

### Create Chaos Rule
```bash
curl -X PUT "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "id": "latency-test-1",
  "experiment": {
    "type": "latency",
    "delayMs": 1000
  },
  "scope": {
    "type": "action",
    "allow_globs": ["indices:data/write/*"]
  },
  "endTimestamp": 1640995200000
}'
```

### List Active Rules
```bash
curl -X GET "localhost:9200/_chaos/rules"
```

### Delete Specific Rule
```bash
curl -X DELETE "localhost:9200/_chaos/rules/{rule_id}"
```

### Force Stop All (Emergency)
```bash
curl -X POST "localhost:9200/_chaos/force_stop"
```

### Re-enable Chaos
```bash
curl -X POST "localhost:9200/_chaos/enable"
```

### Trace Management
```bash
# Start trace
curl -X POST "localhost:9200/_chaos/trace/start?duration_ms=30000"

# List all traces
curl -X GET "localhost:9200/_chaos/trace/list"

# Get trace data
curl -X GET "localhost:9200/_chaos/trace/{request_id}"

# Get SVG visualization
curl -X GET "localhost:9200/_chaos/trace/{request_id}/svg"
```



## Examples

### Test Index Write Resilience
```bash
curl -X PUT "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "id": "write-latency",
  "experiment": {
    "type": "latency",
    "delayMs": 500,
    "sample": 0.1
  },
  "scope": {
    "type": "action",
    "allow_globs": ["indices:data/write/bulk"]
  }
}'
```

### Trace Node Communication
```bash
# Start tracing
TRACE_ID=$(curl -s -X POST "localhost:9200/_chaos/trace/start?name=comm-trace&duration_ms=20000" | jq -r '.request_id')

# Generate some traffic
curl -X PUT "localhost:9200/test/_doc/1" -H "Content-Type: application/json" -d'{"test": "data"}'
curl -X GET "localhost:9200/test/_search"

# Get trace visualization
curl -X GET "localhost:9200/_chaos/trace/$TRACE_ID/svg" > communication.svg
```

### Simulate Network Partition
```bash
curl -X PUT "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "id": "network-partition",
  "experiment": {
    "type": "packet_drop",
    "dropRate": 0.5
  },
  "scope": {
    "type": "node",
    "names": ["data-node-1"]
  }
}'
```

### Memory Pressure Test
```bash
curl -X PUT "localhost:9200/_chaos/rules" -H "Content-Type: application/json" -d'
{
  "id": "memory-stress",
  "experiment": {
    "type": "memory_pressure",
    "memoryToConsumeMB": 1024,
    "holdDurationMs": 60000
  }
}'
```

## Safety Features

- **Force Stop**: Immediately disable all chaos experiments without cluster state updates
- **Sampling**: Control experiment frequency with sample rates
- **Time-based Expiry**: Automatic rule expiration
- **Scoped Targeting**: Limit blast radius to specific components
- **Emergency Recovery**: Re-enable chaos after force stop


## Development

### Running Tests
```bash
./gradlew check
```

### Code Formatting
This project uses Spotless for code formatting with Google Java Format (AOSP style).

```bash
# Check code formatting
./gradlew spotlessCheck

# Apply code formatting
./gradlew spotlessApply
```

Note: `spotlessCheck` runs automatically with `./gradlew check`.

### Running with Plugin Installed
```bash
./gradlew run
```

### Verify Installation
```bash
curl -X GET "localhost:9200/_cat/plugins"
```

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for development guidelines.

## License

This code is licensed under the Apache 2.0 License. See [LICENSE.txt](LICENSE.txt).

## Copyright

Copyright OpenSearch Contributors. See [NOTICE](NOTICE.txt) for details.
