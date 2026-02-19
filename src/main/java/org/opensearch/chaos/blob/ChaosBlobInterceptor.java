/*
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.chaos.blob;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.opensearch.common.blobstore.BlobContainerInterceptor;
import org.opensearch.common.blobstore.BlobMetadata;
import org.opensearch.chaos.service.ChaosService;

import java.io.InputStream;
import java.util.Map;

public class ChaosBlobInterceptor implements BlobContainerInterceptor {

    private static final Logger logger = LogManager.getLogger(ChaosBlobInterceptor.class);
    private final ChaosService chaosService;

    public ChaosBlobInterceptor(ChaosService chaosService) {
        this.chaosService = chaosService;
        logger.info("ChaosBlobInterceptor initialized with ChaosService");
    }

    @Override
    public InputStream interceptReadBlob(String blobName, InputStream originalStream) throws Exception {
        return originalStream;
    }

    @Override
    public void interceptWriteBlob(String blobName, InputStream inputStream, long blobSize, boolean failIfAlreadyExist) {

    }

    @Override
    public void interceptDeleteBlob(String blobName) throws Exception {

    }

    @Override
    public Map<String, BlobMetadata> interceptListBlobs() throws Exception {
        throw new UnsupportedOperationException("interceptListBlobs is not supported in ChaosBlobInterceptor");
    }
}
