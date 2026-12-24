package com.aiot.data.knowledge.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class KnowledgeChunkModelTest {

    @Test
    void shouldImplementEqualsHashCodeAndToString() {
        KnowledgeChunk a = KnowledgeChunk.builder()
                .chunkId("c1").productKey("pk").chunkType("PROPERTY").title("t").content("c").build();
        KnowledgeChunk b = KnowledgeChunk.builder()
                .chunkId("c1").productKey("pk").chunkType("PROPERTY").title("t").content("c").build();
        KnowledgeChunk c = KnowledgeChunk.builder()
                .chunkId("c2").productKey("pk2").chunkType("EVENT").title("t2").content("c2").build();

        assertThat(a).isEqualTo(b);
        assertThat(a.hashCode()).isEqualTo(b.hashCode());
        assertThat(a).isNotEqualTo(c);
        assertThat(a).isNotEqualTo(null);
        assertThat(a).isNotEqualTo(new Object());
        assertThat(a.toString()).contains("c1");
    }

    @Test
    void shouldHandleNullFieldsInEqualsAndHashCode() {
        KnowledgeChunk empty1 = new KnowledgeChunk();
        KnowledgeChunk empty2 = new KnowledgeChunk();

        assertThat(empty1).isEqualTo(empty2);
        assertThat(empty1.hashCode()).isEqualTo(empty2.hashCode());

        KnowledgeChunk partial = KnowledgeChunk.builder().chunkId("only").build();
        KnowledgeChunk partial2 = KnowledgeChunk.builder().chunkId("only").build();
        assertThat(partial).isEqualTo(partial2);
        assertThat(partial).isNotEqualTo(empty1);
    }

    @Test
    void shouldSupportSettersAndAllArgsConstructor() {
        KnowledgeChunk chunk = new KnowledgeChunk("c", "pk", "DOC", "title", "content");
        chunk.setTitle("t2");

        assertThat(chunk.getTitle()).isEqualTo("t2");
        assertThat(chunk.getChunkId()).isEqualTo("c");
        assertThat(chunk.getContent()).isEqualTo("content");
        assertThat(KnowledgeChunk.builder().build().getChunkId()).isNull();
    }
}
