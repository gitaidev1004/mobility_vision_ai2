<script setup>
import { ref } from 'vue'
import { photoApi } from '@/api/inspectionApi'

/**
 * 항목별 사진 올리기.
 *
 * 저장 경로는 서버에서 받아 온다. 화면이 경로를 만들면 규칙이 두 군데에
 * 생기고, 한쪽만 바꾸는 날이 반드시 온다.
 */
const props = defineProps({
  contractNo: { type: String, required: true },
  handoverType: { type: String, required: true },
  item: { type: String, required: true },
  count: { type: Number, default: 0 },
})
const emit = defineEmits(['uploaded'])

const uploading = ref(false)
const message = ref('')

async function upload(event) {
  const file = event.target.files?.[0]
  if (!file) return
  uploading.value = true
  message.value = ''
  try {
    const { data } = await photoApi.issuePath(
      props.contractNo, props.handoverType, props.item)
    // 실제 파일은 저장소로 바로 올린다. 업무 서버는 경로만 받는다.
    await fetch(`/photos/${data.storagePath}`, { method: 'PUT', body: file })
    await photoApi.register(props.contractNo, {
      handoverType: props.handoverType,
      item: props.item,
      storagePath: data.storagePath,
      byteSize: file.size,
      takenAt: new Date().toISOString(),
      uploadedBy: '영업소-담당',
    })
    emit('uploaded', props.item)
  } catch (error) {
    message.value = error.message
  } finally {
    uploading.value = false
  }
}
</script>

<template>
  <div class="slot">
    <label class="pick">
      <input type="file" accept="image/*" capture="environment" @change="upload" />
      <span v-if="uploading">올리는 중…</span>
      <span v-else>사진 {{ count }}장</span>
    </label>
    <p v-if="message" class="err">{{ message }}</p>
  </div>
</template>

<style scoped>
.slot { display: inline-block; }
.pick { border: 1px dashed #c6cad1; border-radius: 5px; padding: 4px 10px;
        font-size: 12px; cursor: pointer; }
.pick input { display: none; }
.err { color: #b42318; font-size: 11px; }
</style>
