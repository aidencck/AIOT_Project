package com.aiot.data.knowledge.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KnowledgeChunk {
    private String chunkId;
    private String productKey;
    private String chunkType;
    private String title;
    private String content;
}
