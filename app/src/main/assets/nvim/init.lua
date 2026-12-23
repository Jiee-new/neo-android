-- neo-android: LazyVim core tuned for Android / touch screens (offline, no native tooling).
local prefix = vim.env.PREFIX or "/data/user/0/com.wiji.nvimdroid/files/usr"
local base = prefix .. "/share/nvimdroid/lazyvim/plugins"
-- `require("lazy")` is shimmed by lua/lazy.lua -> lazy.nvim/lua/init.lua (offline)
vim.opt.rtp:prepend(base .. "/LazyVim")

vim.g.mapleader = " "
vim.g.maplocalleader = "\\"
vim.g.neo_android = true
vim.g.lazyvim_check_order = false -- curated offline Android plugin set
vim.g.loaded_netrw = 1
vim.g.loaded_netrwPlugin = 1

require("lazy").setup({
  {
    "LazyVim/LazyVim",
    dir = base .. "/LazyVim",
    priority = 10000,
    lazy = false,
    config = function()
      require("lazyvim.config").setup({
        colorscheme = "tokyonight",
        news = { lazyvim = false, neovim = false },
        defaults = {
          autocmds = true,
          keymaps = false, -- Android keymaps in lua/config/keymaps.lua
        },
      })
    end,
  },
  {
    "folke/tokyonight.nvim",
    dir = base .. "/tokyonight.nvim",
    priority = 1000,
    lazy = false,
    opts = { style = "night", transparent = false },
    config = function(_, opts)
      require("tokyonight").setup(opts)
      vim.cmd.colorscheme("tokyonight-night")
    end,
  },
  {
    "folke/which-key.nvim",
    dir = base .. "/which-key.nvim",
    event = "VeryLazy",
    opts = {
      preset = "modern",
      timeout = true,
      win = { border = "rounded" },
    },
  },
  {
    "lukas-reineke/indent-blankline.nvim",
    dir = base .. "/indent-blankline.nvim",
    event = "BufReadPost",
    main = "ibl",
    opts = {
      indent = { char = "│" },
      scope = { enabled = false },
      exclude = { filetypes = { "help", "markdown" } },
    },
  },
}, {
  root = prefix .. "/share/nvimdroid/config",
  config = prefix .. "/share/nvimdroid/config",
  data = prefix .. "/share/nvimdroid/data",
  state = prefix .. "/share/nvimdroid/state",
  install = { missing = false },
  checker = { enabled = false },
  change_detection = { enabled = false },
  performance = {
    cache = { enabled = true },
    rtp = { disabled_plugins = { "gzip", "tarPlugin", "zipPlugin", "netrwPlugin", "tutor" } },
  },
})

-- GUI settings from the Android app (files/home/.config/nvim/lua/neo_settings.lua)
local ok, neo = pcall(require, "neo_settings")
if ok and type(neo) == "table" then
  vim.o.wrap = neo.wrap ~= false
  vim.o.number = neo.numbers ~= false
  if neo.theme and neo.theme ~= "" then
    pcall(vim.cmd.colorscheme, neo.theme)
  end
end

-- LazyVim core options/keymaps/autocmds from ~/.config/nvim/lua/config/*
require("lazyvim.config").init()
if ok and type(neo) == "table" and neo.theme and neo.theme ~= "" then
  pcall(vim.cmd.colorscheme, neo.theme)
end

-- Register :Lazy etc. immediately (VeryLazy event may not fire in minimal offline spec)
require("lazy.view.commands").setup()
