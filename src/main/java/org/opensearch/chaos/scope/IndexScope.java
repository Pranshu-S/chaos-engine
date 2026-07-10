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
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.opensearch.chaos.state.ChaosScope;
import org.opensearch.cluster.node.DiscoveryNode;
import org.opensearch.core.common.io.stream.StreamInput;
import org.opensearch.core.common.io.stream.StreamOutput;
import org.opensearch.core.xcontent.XContentBuilder;
import org.opensearch.core.xcontent.XContentParser;

/**
 * Defines a scope of index names for chaos injection, using glob patterns to match indices.
 */
public class IndexScope extends ChaosScope {

    private List<String> names;

    public IndexScope(List<String> names) {
        this.names = names;
    }

    public IndexScope(StreamInput in) throws IOException {
        this.names = in.readOptionalStringList();
    }

    public IndexScope(XContentParser parser) throws IOException {
        while (parser.nextToken() != XContentParser.Token.END_OBJECT) {
            String fieldName = parser.currentName();
            parser.nextToken();
            if ("names".equals(fieldName)) {
                this.names =
                        parser.list().stream().map(Object::toString).collect(Collectors.toList());
            } else {
                parser.skipChildren();
            }
        }
    }

    @Override
    protected void writeInner(StreamOutput out) throws IOException {
        out.writeOptionalStringCollection(names);
    }

    @Override
    protected ScopeType getChaosScopeType() {
        return ScopeType.INDEX;
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder b, Params p) throws IOException {
        b.startObject();
        if (names != null) b.field("names", names);
        b.endObject();
        return b;
    }

    @Override
    public boolean matches(String action, DiscoveryNode node) {
        return true;
    }

    public boolean matchesIndex(String indexName) {
        if (names == null || names.isEmpty()) {
            return true;
        }
        List<Pattern> compiled = names.stream().map(IndexScope::globToRegex).toList();
        for (Pattern p : compiled) {
            if (p.matcher(indexName).matches()) {
                return true;
            }
        }
        return false;
    }

    private static Pattern globToRegex(String glob) {
        StringBuilder sb = new StringBuilder("^");
        for (char c : glob.toCharArray()) {
            switch (c) {
                case '*':
                    sb.append(".*");
                    break;
                case '?':
                    sb.append('.');
                    break;
                case '.':
                case '(':
                case ')':
                case '+':
                case '|':
                case '^':
                case '$':
                case '@':
                case '%':
                case '{':
                case '}':
                case '[':
                case ']':
                case '\\':
                    sb.append('\\').append(c);
                    break;
                default:
                    sb.append(c);
            }
        }
        sb.append('$');
        return Pattern.compile(sb.toString());
    }
}
