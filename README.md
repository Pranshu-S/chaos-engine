# OpenSearch Chaos Engine (beta-v1)

A lightweight chaos plugin for OpenSearch 2.17.x that injects fixed latency into node-to-node transport traffic.
Useful for quickly simulating slow networks during indexing, search, replication, and cluster operations.

Status: 🟡 Beta v1 — runtime enable/disable via REST; stored in cluster state with TTL.

License: Apache-2.0

### What’s new in beta-v1

- ✅ REST API to start a cluster-wide latency window with a duration (TTL).

- ✅ Cluster State metadata (chaos_latency) so the rule persists across restarts and auto-expires.

- ✅ `/_chaos/state` endpoint for human-friendly status.


### API Reference

#### Start/Update latency window

`POST /_chaos/latency`

**Request**
```json
{
  "delay_ms": 250,      
  "duration_ms": 30000  
}
```
**Response**
```json
{
  "delay_ms": 250,
  "expires_at": 1755355464306 
}
```
Notes:
- Calling this again overwrites the current window with a new delay/expiry.
- If delay_ms is 0, the rule effectively disables itself immediately.

#### Read current chaos state
`GET /_chaos/state`

```json
{
  "chaos_latency": {
    "delay_ms": 250,
    "expires_at": 1755355464306,
    "active": true
  }
}
```

#### (Debug) Inspect raw cluster-state metadata

`GET /_cluster/state/metadata?filter_path=metadata.chaos_latency&pretty`

```json
{
  "metadata": {
    "customs": {
      "chaos_latency": {
        "delay_ms": 250,
        "expires_at": 1755355464306
      }
    }
  }
}

```

### SOP: Run with OpenSearch (single node, quick check)

Build OpenSearch tarball (choose one):

macOS
```shell
cd ~/OpenSearch/opensearch
./gradlew :distribution:archives:darwin-tar:assemble -DskipTests
```

Linux
```shell
cd ~/OpenSearch/opensearch
./gradlew :distribution:archives:linux-tar:assemble -DskipTests
```

Unpack:
```shell
mkdir -p ~/OpenSearch/run-os
tar xzf distribution/archives/*-tar/build/distributions/opensearch-2.17.*-*-x64.tar.gz -C ~/OpenSearch/run-os
OS_HOME=$(echo ~/OpenSearch/run-os/opensearch-2.17*)
```

Dev config (disable security for local testing):
```shell
cat >> "$OS_HOME/config/opensearch.yml" <<'YML'
cluster.name: os-dev-217
node.name: node-1
discovery.type: single-node
YML
```

Install plugin:
```shell
ZIP="$(ls -t ~/OpenSearch/chaos-engine/build/distributions/*.zip | head -n1)"
cd "$OS_HOME"
bin/opensearch-plugin remove opensearch-chaos-engine || true
bin/opensearch-plugin install --batch "file://$ZIP"
```

Start & verify:
```shell
./bin/opensearch
```

new terminal:
```shell
curl -s http://localhost:9200/_cat/plugins?v
```

You should see a row for opensearch-chaos-engine. (Single node won’t show latency effects; see multi-node SOP below.)

### SOP: Run Multi-Node (to observe latency)
1) Duplicate the distro into two nodes
    ```shell
   BASE_DIR=$OS_HOME  # from earlier unpack
   NODE1=~/OpenSearch/run-os/node-1
   NODE2=~/OpenSearch/run-os/node-2
   cp -R "$BASE_DIR" "$NODE1"
   cp -R "$BASE_DIR" "$NODE2"
   ```

2) Configure both nodes (no single-node mode)

    node-1 `($NODE1/config/opensearch.yml)`
    ```yaml
    cluster.name: os-dev-217
    node.name: node-1
    network.host: 127.0.0.1
    http.port: 9200
    transport.port: 9300
    discovery.seed_hosts: ["127.0.0.1:9300","127.0.0.1:9301"]
    cluster.initial_cluster_manager_nodes: ["node-1","node-2"]   # only needed on first bootstrap
    ```

    node-2 `($NODE2/config/opensearch.yml)`
    ```yaml
    cluster.name: os-dev-217
    node.name: node-2
    network.host: 127.0.0.1
    http.port: 9201
    transport.port: 9301
    discovery.seed_hosts: ["127.0.0.1:9300","127.0.0.1:9301"]
    ```

(Optional) Smaller heap so both run comfortably
```shell
for N in "$NODE1" "$NODE2"; do
mkdir -p "$N/config/jvm.options.d"
printf "%s\n" "-Xms512m" "-Xmx512m" > "$N/config/jvm.options.d/heap.options"
done
```

(Important) If you previously started nodes with other configs, wipe old state:
```shell
rm -rf "$NODE1/data" "$NODE1/logs" "$NODE2/data" "$NODE2/logs"
```

3) Install the plugin on both nodes
    ```shell
   ZIP="$(ls -t ~/OpenSearch/chaos-engine/build/distributions/*.zip | head -n1)"
   for N in "$NODE1" "$NODE2"; do
   "$N/bin/opensearch-plugin" remove opensearch-chaos-engine || true
   "$N/bin/opensearch-plugin" install --batch "file://$ZIP"
   done
   ```

4) Start the cluster
    Terminal A:
    ```shell
    cd "$NODE1" && ./bin/opensearch
    ```

    Terminal B (after node-1 is up):
    ```shell
    cd "$NODE2" && ./bin/opensearch
    ```

Verify:
```shell
curl -s http://localhost:9200/_cat/nodes?v
curl -s http://localhost:9200/_cat/plugins?v
```

### Configuration (alpha-v1)

- Delay is hard-coded in plugin source, e.g.:
    ```java
    private static final long LATENCY_MS = 250;
    ```
  Change it and rebuild the plugin ZIP to adjust.

- To see logs for each delayed send, add to config/log4j2.properties on each node:
    ```ini
    logger.chaos.name = org.opensearch.chaos.plugin
    logger.chaos.level = debug
    ```
### Troubleshooting

- **Version mismatch**: opensearch.version in the plugin must exactly match the OpenSearch build (including -SNAPSHOT).

- **Create-index 403 / flood stage**
Relax or disable disk watermarks for local dev:
    ```shell
    curl -s -X PUT 'http://localhost:9200/_cluster/settings' -H 'Content-Type: application/json' -d '{
    "persistent": {
    "cluster.routing.allocation.disk.threshold_enabled": false,
    "cluster.blocks.create_index": false,
    "cluster.blocks.read_only": false,
    "cluster.blocks.read_only_allow_delete": false
    }
    }'
    ```

###  Uninstall
```shell
# per node
bin/opensearch-plugin remove opensearch-chaos-engine
```