-- Load bundled lazy.nvim (offline) from assets/lazyvim/plugins/lazy.nvim
local prefix = vim.env.PREFIX or "/data/user/0/com.wiji.nvimdroid/files/usr"
local root = prefix .. "/share/nvimdroid/lazyvim/plugins/lazy.nvim"
package.path = root .. "/lua/?.lua;" .. root .. "/lua/?/init.lua;" .. package.path
local chunk = assert(loadfile(root .. "/lua/init.lua"), "bundled lazy.nvim missing")
return chunk(...)
