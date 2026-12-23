-- Minimal autocmds for Android: keep visual selection, trim trailing whitespace on save.
vim.api.nvim_create_autocmd("TextYankPost", {
  group = vim.api.nvim_create_augroup("neo_android_yank", { clear = true }),
  callback = function() vim.highlight.on_yank({ timeout = 160 }) end,
})

vim.api.nvim_create_autocmd("FileType", {
  group = vim.api.nvim_create_augroup("neo_android_ft", { clear = true }),
  pattern = { "help", "markdown", "text" },
  callback = function() vim.opt_local.wrap = true end,
})
