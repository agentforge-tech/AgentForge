package cloud.changlu.agentforge.service.knowledge.service.agent.vo;

import java.util.ArrayList;
import java.util.List;

/**
 * 知识库搜索工具返回结果。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeSearchVo {

    private String question;
    private List<DocumentHit> hits = new ArrayList<DocumentHit>();

    /** 文档命中项。 */
    public static class DocumentHit {
        private Long id;
        private String title;
        private String uuid;
        private String visitUrl;
        private List<RelationParagraph> relationParagraphs = new ArrayList<RelationParagraph>();

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public String getUuid() {
            return uuid;
        }

        public void setUuid(String uuid) {
            this.uuid = uuid;
        }

        public String getVisitUrl() {
            return visitUrl;
        }

        public void setVisitUrl(String visitUrl) {
            this.visitUrl = visitUrl;
        }

        public List<RelationParagraph> getRelationParagraphs() {
            return relationParagraphs;
        }

        public void setRelationParagraphs(List<RelationParagraph> relationParagraphs) {
            this.relationParagraphs = relationParagraphs;
        }
    }

    /** 相关段落。 */
    public static class RelationParagraph {
        private String headType;
        private String text;
        private double score;

        public RelationParagraph() {}

        public RelationParagraph(String headType, String text, double score) {
            this.headType = headType;
            this.text = text;
            this.score = score;
        }

        public String getHeadType() {
            return headType;
        }

        public void setHeadType(String headType) {
            this.headType = headType;
        }

        public String getText() {
            return text;
        }

        public void setText(String text) {
            this.text = text;
        }

        public double getScore() {
            return score;
        }

        public void setScore(double score) {
            this.score = score;
        }
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public List<DocumentHit> getHits() {
        return hits;
    }

    public void setHits(List<DocumentHit> hits) {
        this.hits = hits;
    }
}
