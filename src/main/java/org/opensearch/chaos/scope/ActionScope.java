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
 * Defines a scope of transport actions for chaos injection, using glob patterns to allow or
 * restrict actions.
 */
public class ActionScope extends ChaosScope {

    private List<String> allowGlobs;

    public ActionScope(List<String> allowGlobs) {
        this.allowGlobs = allowGlobs;
    }

    public ActionScope(StreamInput in) throws IOException {
        this.allowGlobs = in.readOptionalStringList();
    }

    public ActionScope(XContentParser parser) throws IOException {
        while (parser.nextToken() != XContentParser.Token.END_OBJECT) {
            String fieldName = parser.currentName();
            parser.nextToken();
            if ("allow_globs".equals(fieldName)) {
                this.allowGlobs =
                        parser.list().stream().map(Object::toString).collect(Collectors.toList());
            } else {
                parser.skipChildren();
            }
        }
    }

    @Override
    protected void writeInner(StreamOutput out) throws IOException {
        out.writeOptionalStringCollection(allowGlobs);
    }

    @Override
    protected ScopeType getChaosScopeType() {
        return ScopeType.ACTION;
    }

    @Override
    public XContentBuilder toXContent(XContentBuilder b, Params p) throws IOException {
        b.startObject();
        if (allowGlobs != null) b.field("allow_globs", allowGlobs);
        b.endObject();
        return b;
    }

    @Override
    public boolean matches(String action, DiscoveryNode node, String blobs) {
        if (allowGlobs == null || allowGlobs.isEmpty()) {
            return true;
        }
        String base = action.replaceAll("\\[.*\\]$", "");
        List<Pattern> compiled = allowGlobs.stream().map(ActionScope::globToRegex).toList();

        for (Pattern p : compiled) {
            if (p.matcher(action).matches() || p.matcher(base).matches()) {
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
