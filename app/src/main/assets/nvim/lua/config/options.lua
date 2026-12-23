-- Android-tuned LazyVim defaults: touch-friendly, low memory, no desktop binaries.
local o = vim.opt

o.number = true
o.relativenumber = false
o.wrap = true
o.linebreak = true
o.breakindent = true
o.showbreak = "↳ "
o.tabstop = 2
o.shiftwidth = 2
o.softtabstop = 2
o.expandtab = true
o.autoindent = true
o.smartindent = true
o.mouse = "a"
o.clipboard = ""
o.termguicolors = true
o.showmode = false
o.ruler = true
o.laststatus = 2
o.cmdheight = 1
o.signcolumn = "yes:1"
o.scrolloff = 3
o.sidescrolloff = 4
o.updatetime = 250
o.timeoutlen = 450
o.ttimeoutlen = 60
o.encoding = "utf-8"
o.fileencoding = "utf-8"
o.backup = false
o.writebackup = false
o.swapfile = false
o.undofile = false
o.splitbelow = true
o.splitright = true
o.ignorecase = true
o.smartcase = true
o.incsearch = true
o.hlsearch = false
o.completeopt = { "menu", "menuone", "noselect" }
o.fillchars = { eob = " " }
o.shortmess:append("Ic")
o.statusline = " %f %m %= %l:%c "

vim.g.diagnostics_virtual_text = false
