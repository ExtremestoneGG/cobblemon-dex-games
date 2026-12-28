// SPDX-License-Identifier: GPL-3.0-or-later
// Apply only to a dedicated, pinned Azahar checkout.
import {readFileSync, writeFileSync, copyFileSync} from 'node:fs';
import {resolve} from 'node:path';
import {execFileSync} from 'node:child_process';
const src=resolve(process.argv[2]??'build/azahar-src');
if(execFileSync('git',['-C',src,'rev-parse','HEAD'],{encoding:'utf8'}).trim()!=='5f885223e336d9059835cc37255a3999f7dcb042')
    throw Error('Unexpected Azahar revision.');
const path=f=>resolve(src,'src/citra_libretro',f);
const read=f=>readFileSync(path(f),'utf8').replaceAll('\r\n','\n');
function edit(file,changes,include){
    let code=read(file);
    for(const [before,after] of changes){
        if(code.includes(after))continue;
        if(code.split(before).length!==2)throw Error('Unexpected source context in '+file);
        code=code.replace(before,after);
    }
    if(include){
        const line='#include "'+include+'"';
        if(!code.includes(line))code=code.trimEnd()+'\n\n'+line+'\n';
        const url=new URL(include,import.meta.url);
        let previous;
        try{previous=readFileSync(path(include));}catch(e){if(e.code!=='ENOENT')throw e;}
        if(!readFileSync(url).equals(previous??Buffer.alloc(0))){
            copyFileSync(url,path(include));
            // Also invalidate the owner when a localized MSVC /showIncludes trace is unavailable.
            writeFileSync(path(file),code);
        }
    }
    if(code!==read(file))writeFileSync(path(file),code);
}
edit('citra_libretro.cpp',[], 'azahar-dex.inc');
// SDL and the GameCube adapter are both disabled for libretro on Windows.
edit('../input_common/main.cpp',[
    ['    const auto native_button{','    [[maybe_unused]] const auto native_button{'],
    ['    const auto native_analog{','    [[maybe_unused]] const auto native_analog{'],
]);
edit('core_settings.cpp',[
    ['    Settings::values.use_disk_shader_cache =',`    Settings::values.async_shader_compilation =
        Settings::values.graphics_api.GetValue() == Settings::GraphicsAPI::Vulkan &&
        LibRetro::FetchVariable("citra_async_shader_compilation", config::disabled) == config::enabled;
    Settings::values.async_custom_loading =
        LibRetro::FetchVariable("citra_async_custom_loading", config::enabled) == config::enabled;

    Settings::values.use_disk_shader_cache =`],
]);
edit('libretro_vk.cpp',[
    // Flush hands work to another thread. Wait for submission, not GPU completion.
    ['    vulkan_intf->set_image(', '    scheduler.WaitWorker();\n    vulkan_intf->set_image('],
    ['    // wait_thread will be automatically stopped by jthread destructor',
     '    wait_thread.request_stop();\n    wait_cv.notify_all();\n    wait_thread.join();'],
    ['    // Recreate output texture with new dimensions',
     '    device.waitIdle();\n    DestroyFrameResources();\n    // Recreate output texture with new dimensions'],
], 'azahar-vk.inc');
