# OpenSearch Chaos Engine — **Beta v2 (M1: Rules Engine)**

Status: Beta — cluster-state–backed rules, REST API, selectors, additive latency, best-effort force-stop.  
OpenSearch: 2.17.x • License: Apache-2.0

## What’s new in **beta-v2**

- Cluster-state metadata (`chaos_rules`) to store multiple rules
- REST API: create/list/get rules; best-effort `force_stop`
- Selectors: target by direction (outbound/inbound/both), nodes (ids/names/roles/attributes), and actions (glob prefixes)
- Composition: multiple latencies **add**; precedence **block > drop > latency** (block/drop placeholders for now)
- Idempotent create: same payload → same rule id; TTL extended on re-POST
---

### API Reference

#### Create a rule
`POST /_chaos/rules`

```json
{
  "effect":   { "type": "latency", "delay_ms": 400 },
  "selector": {
    "direction": "outbound",              // optional: outbound|inbound|both
    "nodes":   {                          // all optional; null ⇒ match all
      "ids":   ["PSFMnNo..."],            // node ids
      "names": ["node-2"],                // node names
      "roles": ["data","ingest"],         // role names
      "attributes": { "rack": "r1" }      // node.attr.foo
    },
    "actions": { "allow_globs": ["indices:data/read/*"] } // null ⇒ all actions
  },
  "duration_ms": 30000
}
```

Sample Response:
```
{ "id": "a1b2c3d4e5f6", "expires_at": 1755363051670 }
```
- Idempotent: re-POST same body returns the same "id" and extends "expires_at".

### List rules
`GET /_chaos/rules`

### Get one
`GET /_chaos/rules/{id}`

### Best-effort force stop (local, ephemeral)
`POST /_chaos/force_stop`
```json
{ "ids": ["a1b2c3d4e5f6", "deadbeef1234"] }
```

- Immediately tells every node to suppress these rules locally (no cluster-state write).
- Rules still exist in cluster-state; next state publish may re-apply unless you disable/delete (planned).

### Selectors & Matching

- direction: outbound|inbound|both (currently enforced on outbound)
- nodes: any combination of ids / names / roles / attributes must match
- actions: glob list matched against the full action (and base form without trailing "[...]" phase)
- null/omitted selector fields ⇒ “match all” for that dimension

### Persistence & Inspection

- Stored in cluster-state under metadata.customs.chaos_rules
- Inspect:
  `GET /_cluster/state/metadata?filter_path=metadata.chaos_rules&pretty`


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