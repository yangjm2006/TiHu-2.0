<script setup lang="ts">
import ReaderName from './ReaderName.vue'
import type { DiscussionAuthor } from '../models/discussion'
import { useSession } from '../stores/session'

defineProps<{ author: DiscussionAuthor | null; createTime: string; editTime?: string | null; replyTo?: string }>()
const session = useSession()

function dateLabel(value: string) {
  return value.slice(0, 16).replace('T', ' ')
}
</script>

<template>
  <div class="discussion-byline">
    <ReaderName v-if="author && session.user" :reader="author" />
    <span v-else class="discussion-author">{{ author?.username ?? '已注销读者' }}</span>
    <span v-if="replyTo" class="discussion-reply-to">回复 {{ replyTo }}</span>
    <time :datetime="createTime">{{ dateLabel(createTime) }}</time>
    <span v-if="editTime" :title="dateLabel(editTime)">已编辑</span>
  </div>
</template>
