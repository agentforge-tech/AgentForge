<template>
  <component :is="currentComponent" v-if="currentComponent" @open-nav="$emit('open-nav')" />
</template>

<script>
import { getKnowledgeBaseInfo, getKnowledgeBaseInfoBySlug } from '../../api/knowledgebaseApi'
import KnowledgeDetail from './KnowledgeDetail.vue'
import KnowledgeCustomDetail from './custom/KnowledgeCustomDetail.vue'

export default {
  name: 'KnowledgeDetailEntry',
  components: {
    KnowledgeDetail,
    KnowledgeCustomDetail
  },
  data() {
    return {
      currentComponent: null
    }
  },
  async created() {
    await this.resolveComponent()
  },
  watch: {
    '$route.params.id': {
      handler() {
        this.resolveComponent()
      }
    },
    '$route.params.slug': {
      handler() {
        this.resolveComponent()
      }
    }
  },
  methods: {
    async resolveComponent() {
      const knowledgeId = Number(this.$route.params.id)
      const knowledgeSlug = this.$route.params.slug
      if (!knowledgeId && !knowledgeSlug) {
        this.currentComponent = 'KnowledgeDetail'
        return
      }

      try {
        const response = knowledgeId
          ? await getKnowledgeBaseInfo(knowledgeId)
          : await getKnowledgeBaseInfoBySlug(knowledgeSlug)
        const knowledge = response.data || {}
        if (knowledge.type === 'CUSTOM') {
          this.currentComponent = 'KnowledgeCustomDetail'
        } else if (!knowledgeId && knowledge.id) {
          await this.$router.replace(`/knowledge/${knowledge.id}`)
        } else {
          this.currentComponent = 'KnowledgeDetail'
        }
      } catch (error) {
        console.error('获取知识库详情失败:', error)
        this.currentComponent = 'KnowledgeDetail'
      }
    }
  }
}
</script>
