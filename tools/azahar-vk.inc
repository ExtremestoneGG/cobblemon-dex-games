// SPDX-License-Identifier: GPL-3.0-or-later
// Off-screen libretro frontend for Azahar 5f88522, included at the end of libretro_vk.cpp.
// A worker owns a single device. There is no swapchain, window or Minecraft GPU handle.
namespace DexVideo {
struct Transfer {
    VkBuffer buffer{};
    VkDeviceMemory memory{};
    VkCommandBuffer commands{};
    VkFence fence{};
    void* mapped{};
    bool pending{};
};
struct Host {
    retro_hw_render_interface_vulkan api{};
    std::mutex queue;
    VkCommandPool pool{};
    Transfer slots[2]{};
    VkImage image{};
    unsigned scale{}, index{};
    bool delayed{}, failed{};
    void release();
    void clearTransfers();
    void createTransfers();
    void allocate(Transfer& transfer);
    bool start(PFN_vkGetInstanceProcAddr proc);
    void submit(Transfer& transfer);
    void complete(Transfer& transfer);
};
static Host host;
static void check(VkResult code) {
    if (code != VK_SUCCESS) throw std::runtime_error("Vulkan operation failed");
}
static auto& fn = VULKAN_HPP_DEFAULT_DISPATCHER;
void Host::clearTransfers() {
    auto device = api.device;
    if (device) {
        fn.vkDeviceWaitIdle(device);
        if (pool) fn.vkDestroyCommandPool(device, pool, nullptr);
        for (auto& t : slots) {
            if (t.mapped) fn.vkUnmapMemory(device, t.memory);
            if (t.fence) fn.vkDestroyFence(device, t.fence, nullptr);
            if (t.buffer) fn.vkDestroyBuffer(device, t.buffer, nullptr);
            if (t.memory) fn.vkFreeMemory(device, t.memory, nullptr);
            t = {};
        }
    }
    pool = {};
    image = {};
    index = 0;
    failed = false;
}
void Host::release() {
    clearTransfers();
    if (api.device) fn.vkDestroyDevice(api.device, nullptr);
    if (api.instance) fn.vkDestroyInstance(api.instance, nullptr);
    api = {};
}
void Host::allocate(Transfer& t) {
    auto device = api.device;
    VkBufferCreateInfo desc{VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO};
    desc.size = 400u * 480u * 4u * scale * scale;
    desc.usage = VK_BUFFER_USAGE_TRANSFER_DST_BIT;
    check(fn.vkCreateBuffer(device, &desc, nullptr, &t.buffer));
    VkMemoryRequirements req{};
    fn.vkGetBufferMemoryRequirements(device, t.buffer, &req);
    VkPhysicalDeviceMemoryProperties props{};
    fn.vkGetPhysicalDeviceMemoryProperties(api.gpu, &props);
    VkMemoryAllocateInfo info{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};
    info.allocationSize = req.size;
    info.memoryTypeIndex = UINT32_MAX;
    constexpr auto required = VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;
    for (uint32_t i = 0; i < props.memoryTypeCount; ++i) {
        auto flags = props.memoryTypes[i].propertyFlags;
        if (!(req.memoryTypeBits & (1u << i)) || (flags & required) != required) continue;
        info.memoryTypeIndex = i;
        if (flags & VK_MEMORY_PROPERTY_HOST_CACHED_BIT) break;
    }
    if (info.memoryTypeIndex == UINT32_MAX) throw std::runtime_error("No readback memory");
    check(fn.vkAllocateMemory(device, &info, nullptr, &t.memory));
    check(fn.vkBindBufferMemory(device, t.buffer, t.memory, 0));
    check(fn.vkMapMemory(device, t.memory, 0, VK_WHOLE_SIZE, 0, &t.mapped));
    VkFenceCreateInfo fence{VK_STRUCTURE_TYPE_FENCE_CREATE_INFO};
    check(fn.vkCreateFence(device, &fence, nullptr, &t.fence));
    VkCommandBufferAllocateInfo commands{VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO};
    commands.commandPool = pool;
    commands.commandBufferCount = 1;
    check(fn.vkAllocateCommandBuffers(device, &commands, &t.commands));
}
bool Host::start(PFN_vkGetInstanceProcAddr proc) {
    if (!proc || api.instance || scale < 1 || scale > 3) return false;
    fn.init(proc);
    VkInstanceCreateInfo ci{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};
    ci.pApplicationInfo = LibRetro::GetVulkanApplicationInfo();
    const char* exts[] = {VK_KHR_SURFACE_EXTENSION_NAME};
    ci.enabledExtensionCount = 1;
    ci.ppEnabledExtensionNames = exts;
    check(fn.vkCreateInstance(&ci, nullptr, &api.instance));
    fn.init(vk::Instance{api.instance});
    uint32_t count = 0;
    check(fn.vkEnumeratePhysicalDevices(api.instance, &count, nullptr));
    std::vector<VkPhysicalDevice> gpus(count);
    check(fn.vkEnumeratePhysicalDevices(api.instance, &count, gpus.data()));
    retro_vulkan_context ctx{};
    for (auto gpu : gpus) {
        VkPhysicalDeviceProperties properties{};
        fn.vkGetPhysicalDeviceProperties(gpu, &properties);
        if (properties.apiVersion < VK_API_VERSION_1_1 ||
            properties.deviceType == VK_PHYSICAL_DEVICE_TYPE_CPU) continue;
        if (LibRetro::CreateVulkanDevice(&ctx, api.instance, gpu, nullptr, proc,
                                        nullptr, 0, nullptr, 0, nullptr)) break;
    }
    if (!ctx.device) return false;
    api.interface_type = RETRO_HW_RENDER_INTERFACE_VULKAN;
    api.interface_version = RETRO_HW_RENDER_INTERFACE_VULKAN_VERSION;
    api.handle = this;
    api.device = ctx.device;
    api.gpu = ctx.gpu;
    api.queue = ctx.queue;
    api.queue_index = ctx.queue_family_index;
    api.get_instance_proc_addr = proc;
    api.get_device_proc_addr = fn.vkGetDeviceProcAddr;
    api.lock_queue = [](void* h) { static_cast<Host*>(h)->queue.lock(); };
    api.unlock_queue = [](void* h) { static_cast<Host*>(h)->queue.unlock(); };
    api.set_image = [](void* h, const retro_vulkan_image* im, uint32_t n, const VkSemaphore*, uint32_t family) {
        auto& self = *static_cast<Host*>(h);
        if (!im || n || family != self.api.queue_index ||
            im->image_layout != VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL ||
            im->create_info.format != VK_FORMAT_R8G8B8A8_UNORM) self.failed = true;
        else self.image = im->create_info.image;
    };
    fn.init(vk::Device{ctx.device});
    createTransfers();
    return true;
}
void Host::createTransfers() {
    VkCommandPoolCreateInfo desc{VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO};
    desc.flags = VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT;
    desc.queueFamilyIndex = api.queue_index;
    check(fn.vkCreateCommandPool(api.device, &desc, nullptr, &pool));
    allocate(slots[0]);
    if (delayed) allocate(slots[1]);
}
void Host::complete(Transfer& t) {
    if (!t.pending) return;
    check(fn.vkWaitForFences(api.device, 1, &t.fence, VK_TRUE, 5000000000ULL));
    check(fn.vkResetFences(api.device, 1, &t.fence));
    t.pending = false;
}
void Host::submit(Transfer& t) {
    complete(t);
    const auto cmd = t.commands;
    VkCommandBufferBeginInfo begin{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
    begin.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
    check(fn.vkBeginCommandBuffer(cmd, &begin));
    VkImageMemoryBarrier imageBarrier{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
    imageBarrier.srcQueueFamilyIndex = imageBarrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    imageBarrier.srcAccessMask = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
    imageBarrier.dstAccessMask = VK_ACCESS_TRANSFER_READ_BIT;
    imageBarrier.oldLayout = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
    imageBarrier.newLayout = VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
    imageBarrier.image = image;
    imageBarrier.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
    fn.vkCmdPipelineBarrier(cmd, VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT,
        VK_PIPELINE_STAGE_TRANSFER_BIT, 0, 0, nullptr, 0, nullptr, 1, &imageBarrier);
    VkBufferImageCopy region{};
    region.imageSubresource = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1};
    region.imageExtent = {400u * scale, 480u * scale, 1};
    fn.vkCmdCopyImageToBuffer(cmd, image, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, t.buffer, 1, &region);
    std::swap(imageBarrier.oldLayout, imageBarrier.newLayout);
    std::swap(imageBarrier.srcAccessMask, imageBarrier.dstAccessMask);
    VkMemoryBarrier hostBarrier{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
    hostBarrier.srcAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
    hostBarrier.dstAccessMask = VK_ACCESS_HOST_READ_BIT;
    fn.vkCmdPipelineBarrier(cmd, VK_PIPELINE_STAGE_TRANSFER_BIT,
        VK_PIPELINE_STAGE_HOST_BIT | VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT,
        0, 1, &hostBarrier, 0, nullptr, 1, &imageBarrier);
    check(fn.vkEndCommandBuffer(cmd));
    VkSubmitInfo submitInfo{VK_STRUCTURE_TYPE_SUBMIT_INFO};
    submitInfo.commandBufferCount = 1;
    submitInfo.pCommandBuffers = &cmd;
    std::scoped_lock guard{queue};
    check(fn.vkQueueSubmit(api.queue, 1, &submitInfo, t.fence));
    t.pending = true;
}
} // namespace DexVideo

extern "C" __declspec(dllexport) void dex_vk_close() {
    DexVideo::host.release();
}
extern "C" __declspec(dllexport) void* dex_vk_open(PFN_vkGetInstanceProcAddr proc,
                                                    unsigned scale, int delayed) {
    auto& h = DexVideo::host;
    h.scale = scale;
    h.delayed = delayed != 0;
    try {
        if (h.start(proc)) return &h.api;
    } catch (...) {}
    h.release();
    return nullptr;
}
extern "C" __declspec(dllexport) int dex_vk_read(u16* dst, unsigned length) {
    auto& h = DexVideo::host;
    if (!dst || !h.image || h.failed || length != 400u * 480u * h.scale * h.scale) return -1;
    try {
        auto& active = h.slots[h.index];
        h.submit(active);
        if (h.delayed) h.index ^= 1;
        auto& ready = h.slots[h.index];
        if (!ready.pending) return 0;
        h.complete(ready);
        auto rgba = static_cast<const u32*>(ready.mapped);
        for (unsigned i = 0; i < length; ++i) {
            const u32 c = rgba[i];
            dst[i] = static_cast<u16>(((c & 0xf8) << 8) | ((c >> 5) & 0x07e0) | ((c >> 19) & 31));
        }
        return 1;
    } catch (...) {
        h.failed = true;
        return -1;
    }
}
extern "C" __declspec(dllexport) int dex_vk_resize(unsigned scale) {
    auto& h = DexVideo::host;
    if (!h.api.device || scale < 1 || scale > 3) return 0;
    try {
        h.clearTransfers();
        h.scale = scale;
        h.createTransfers();
        return 1;
    } catch (...) {
        h.failed = true;
        return 0;
    }
}
