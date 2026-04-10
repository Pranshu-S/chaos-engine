/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.scope;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.opensearch.chaos.state.ChaosScope;
import org.opensearch.cluster.node.DiscoveryNode;
import org.opensearch.cluster.node.DiscoveryNodeRole;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.core.xcontent.XContentParser;

/**
 * Defines a scope of nodes for chaos injection based on node IDs, names, roles, or custom
 * attributes.
 */
public class NodeScope extends ChaosScope {

    private List<String> ids;
    private List<String> names;
    private List<String> roles;
    private Map<String, String> attributes;

    public NodeScope(
            List<String> ids,
            List<String> names,
            List<String> roles,
            Map<String, String> attributes) {
        this.ids = ids;
        this.names = names;
        this.roles = roles;
        this.attributes = attributes;
    }

    public static NodeScope forRoles(List<String> roles) {
        return new NodeScope(null, null, roles, null);
    }

    public NodeScope(StreamInput in) throws IOException {
        this.ids = in.readOptionalStringList();
        this.names = in.readOptionalStringList();
        this.roles = in.readOptionalStringList();
        this.attributes =
                in.readBoolean()
                        ? in.readMap(StreamInput::readString, StreamInput::readString)
                        : null;
    }

    public NodeScope(XContentParser parser) throws IOException {
        while (parser.nextToken() != XContentParser.Token.END_OBJECT) {
            String fieldName = parser.currentName();
            parser.nextToken();
            switch (fieldName) {
                case "ids":
                    this.ids =
                            parser.list().stream()
                                    .map(Object::toString)
                                    .collect(Collectors.toList());
                    break;
                case "names":
                    this.names =
                            parser.list().stream()
                                    .map(Object::toString)
                                    .collect(Collectors.toList());
                    break;
                case "roles":
                    this.roles =
                            parser.list().stream()
                                    .map(Object::toString)
                                    .collect(Collectors.toList());
                    break;
                case "attributes":
                    this.attributes =
                            parser.map().entrySet().stream()
                                    .collect(
                                            Collectors.toMap(
                                                    Map.Entry::getKey,
                                                    e -> e.getValue().toString()));
                    break;
                default:
                    parser.skipChildren();
            }
        }
    }

    @Override
    protected void writeInner(StreamOutput out) throws IOException {
        out.writeOptionalStringCollection(ids);
        out.writeOptionalStringCollection(names);
        out.writeOptionalStringCollection(roles);
        out.writeBoolean(attributes != null);
        if (attributes != null) {
            out.writeMap(attributes, StreamOutput::writeString, StreamOutput::writeString);
        }
    }

    @Override
    protected ScopeType getChaosScopeType() {
        return ScopeType.NODE;
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder b, Params p) throws IOException {
        b.startObject();
        if (ids != null) b.field("ids", ids);
        if (names != null) b.field("names", names);
        if (roles != null) b.field("roles", roles);
        if (attributes != null) b.field("attributes", attributes);
        b.endObject();
        return b;
    }

    @Override
    public boolean matches(String action, DiscoveryNode node, String blobs) {
        if (ids != null && !ids.isEmpty() && !ids.contains(node.getId())) return false;
        if (names != null && !names.isEmpty() && !names.contains(node.getName())) return false;
        if (roles != null && !roles.isEmpty()) {
            var roleNames =
                    node.getRoles().stream()
                            .map(DiscoveryNodeRole::roleName)
                            .collect(Collectors.toSet());
            if (!roleNames.containsAll(roles)) {
                return false;
            }
        }
        if (attributes != null && !attributes.isEmpty()) {
            for (var e : attributes.entrySet()) {
                String v = node.getAttributes().get(e.getKey());
                if (v == null || !v.equals(e.getValue())) {
                    return false;
                }
            }
        }
        return true;
    }
}
