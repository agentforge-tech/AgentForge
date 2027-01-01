<template>
  <div class="af-models" :class="{ 'af-models--nav-open': navOpen }">
    <div v-if="navOpen" class="af-sidebar-backdrop" @click="navOpen = false"></div>
    <AppSidebar />
    <main class="af-workspace">
      <section style="flex:1; min-height:0; overflow:auto">
        <KnowledgeDetailEntry ref="view" @open-nav="navOpen = true" />
      </section>
    </main>
  </div>
</template>

<script>
import AppSidebar from '../../components/AppSidebar.vue'
import KnowledgeDetailEntry from './KnowledgeDetailEntry.vue'

export default {
  components: { AppSidebar, KnowledgeDetailEntry },
  data: () => ({ navOpen: false })
}
</script>
