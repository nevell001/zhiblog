<template>
  <div class="user-info-head" @click="editCropper()">
    <img :src="options.img" title="点击上传头像" class="img-circle img-lg" />
    <el-dialog
      v-model="open"
      :title="title"
      width="800px"
      append-to-body
      @opened="modalOpened"
      @close="closeDialog"
    >
      <el-row>
        <el-col :xs="24" :md="12" :style="{ height: '350px' }">
          <!-- 拖动任意位置都是移动图片；选框锁定在图片内，导出不会带上图片外的空白 -->
          <vue-cropper
            v-if="visible"
            ref="cropper"
            :img="options.img"
            :info="true"
            :auto-crop="options.autoCrop"
            :auto-crop-width="options.autoCropWidth"
            :auto-crop-height="options.autoCropHeight"
            :fixed-box="options.fixedBox"
            :center-box="true"
            :can-move-box="false"
            :output-type="options.outputType"
            @real-time="realTime"
          />
        </el-col>
        <el-col :xs="24" :md="12" :style="{ height: '350px' }" class="avatar-preview-col">
          <div class="avatar-upload-preview">
            <img :src="options.previews.url" :style="options.previews.img" />
          </div>
        </el-col>
      </el-row>
      <br />
      <el-row>
        <el-col :lg="2" :md="2">
          <el-upload
            action="#"
            :http-request="requestUpload"
            :show-file-list="false"
            :before-upload="beforeUpload"
          >
            <el-button>
              选择
              <el-icon class="el-icon--right">
                <Upload />
              </el-icon>
            </el-button>
          </el-upload>
        </el-col>
        <el-col :lg="{ span: 1, offset: 2 }" :md="2">
          <el-button icon="Plus" @click="changeScale(1)" />
        </el-col>
        <el-col :lg="{ span: 1, offset: 1 }" :md="2">
          <el-button icon="Minus" @click="changeScale(-1)" />
        </el-col>
        <el-col :lg="{ span: 1, offset: 1 }" :md="2">
          <el-button icon="RefreshLeft" @click="rotateLeft()" />
        </el-col>
        <el-col :lg="{ span: 1, offset: 1 }" :md="2">
          <el-button icon="RefreshRight" @click="rotateRight()" />
        </el-col>
        <el-col :lg="{ span: 2, offset: 6 }" :md="2">
          <el-button type="primary" :loading="loading" :disabled="loading" @click="uploadImg()">
            {{ loading ? '上传中...' : '提 交' }}
          </el-button>
        </el-col>
      </el-row>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import 'vue-cropper/dist/index.css'
import { VueCropper } from 'vue-cropper'
import { uploadAvatar } from '@/api/system/user'
import { getBlogSettingsAnonymous } from '@/api/blog/setting'
import { useBlogSettingsStore } from '@/stores/blogSettings'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
const blogSettingsStore = useBlogSettingsStore()
const { proxy } = getCurrentInstance()

const open = ref(false)
const visible = ref(false)
const loading = ref(false)
const title = ref('修改头像')

//图片裁剪数据
const options = reactive({
  img: userStore.avatar, // 裁剪图片的地址
  autoCrop: true, // 是否默认生成截图框
  autoCropWidth: 200, // 默认生成截图框宽度
  autoCropHeight: 200, // 默认生成截图框高度
  fixedBox: true, // 固定截图框大小 不允许改变
  outputType: 'png', // 默认生成截图为PNG格式
  filename: 'avatar', // 文件名称
  previews: {} as { url?: string; img?: any } //预览数据
})

/** 编辑头像 */
function editCropper() {
  open.value = true
}

/** 打开弹出层结束时的回调 */
function modalOpened() {
  visible.value = true
}

/** 覆盖默认上传行为 */
function requestUpload() {}

/** 向左旋转 */
function rotateLeft() {
  ;(proxy.$refs.cropper as any).rotateLeft()
  syncPreview()
}

/** 向右旋转 */
function rotateRight() {
  ;(proxy.$refs.cropper as any).rotateRight()
  syncPreview()
}

/** 预览更新有 16ms 节流，旋转末尾「选框被钳制」那一拍会被丢弃，延迟一拍强制刷新 */
function syncPreview() {
  setTimeout(() => (proxy.$refs.cropper as any)?.showPreview?.(), 40)
}

/** 图片缩放 */
function changeScale(num) {
  num = num || 1
  ;(proxy.$refs.cropper as any).changeScale(num)
}

/** 上传预处理 */
function beforeUpload(file) {
  if (file.type.indexOf('image/') === -1) {
    ;(proxy as any).$modal.msgError('文件格式错误，请上传图片类型,如：JPG，PNG后缀的文件。')
  } else {
    const reader = new FileReader()
    reader.readAsDataURL(file)
    reader.onload = () => {
      options.img = String(reader.result || '')
      options.filename = file.name
    }
  }
}

/** 上传图片 */
function uploadImg() {
  // 防止重复提交
  if (loading.value) {
    return
  }

  loading.value = true
  ;(proxy.$refs.cropper as any).getCropBlob((data: any) => {
    const formData = new FormData()
    formData.append('avatarfile', data, options.filename)
    uploadAvatar(formData)
      .then(async (response: any) => {
        open.value = false
        options.img = (import.meta.env?.VITE_APP_BASE_API || '/dev-api') + response.imgUrl
        userStore.avatar = options.img

        // 顶部导航栏读的是 userStore.avatar；其它标签页/设备读的是 Redis 里的登录快照，
        // 重新拉一次 /auth/user/info 让本会话的头像与后端一致，避免导航栏停留在旧图。
        userStore.getInfo().catch(() => {})

        // 前台页脚与侧边栏的作者头像来自博客设置，上传成功后同步刷新，切回前台立即生效
        try {
          const settingsRes = await getBlogSettingsAnonymous()
          const settings = (settingsRes as any)?.data
          if (settings && typeof settings === 'object') {
            blogSettingsStore.updateBlogSettings(settings)
          }
        } catch {
          // 拉取失败时沿用已有值，不阻断上传成功的提示
        }

        ;(proxy as any).$modal.msgSuccess('修改成功')
        visible.value = false
      })
      .catch(error => {
        console.error('上传头像失败:', error)
        ;(proxy as any).$modal.msgError('上传失败，请重试')
      })
      .finally(() => {
        loading.value = false
      })
  })
}

/** 实时预览 */
function realTime(data) {
  options.previews = data
}

/** 关闭窗口 */
function closeDialog() {
  options.img = userStore.avatar
  visible.value = false
}
</script>

<style lang="scss" scoped>
.user-info-head {
  position: relative;
  display: inline-block;
  height: 120px;
}

/* 预览圆（global 的 .avatar-upload-preview）以本列为定位基准居中 */
.avatar-preview-col {
  position: relative;
}

.user-info-head:hover:after {
  content: '+';
  position: absolute;
  left: 0;
  right: 0;
  top: 0;
  bottom: 0;
  color: #eee;
  background: rgba(0, 0, 0, 0.5);
  font-size: var(--admin-font-size-2xl);
  font-style: normal;
  -webkit-font-smoothing: antialiased;
  -moz-osx-font-smoothing: grayscale;
  cursor: pointer;
  line-height: 110px;
  border-radius: 50%;
}

/* 深色模式 */
html.dark .user-info-head:hover:after {
  color: var(--mo-n200);
  background: rgba(0, 0, 0, 0.7);
}
</style>
