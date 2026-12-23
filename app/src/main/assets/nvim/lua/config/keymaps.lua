-- Touch-friendly LazyVim keymaps (Space = leader, available via keybar LEADER key).
local map = vim.keymap.set

-- Save / quit / buffers
map("n", "<leader>w", "<cmd>write<cr>", { desc = "Save" })
map("n", "<leader>q", "<cmd>quit<cr>", { desc = "Quit" })
map("n", "<leader>W", "<cmd>wall<cr>", { desc = "Save All" })
map("n", "<leader>Q", "<cmd>qall<cr>", { desc = "Quit All" })
map("n", "<leader>n", "<cmd>bnext<cr>", { desc = "Next Buffer" })
map("n", "<leader>p", "<cmd>bprev<cr>", { desc = "Prev Buffer" })
map("n", "<leader>d", "<cmd>bdelete<cr>", { desc = "Delete Buffer" })

-- Built-in navigation (no telescope / ripgrep needed offline)
map("n", "<leader>e", "<cmd>Explore<cr>", { desc = "Explorer" })
map("n", "<leader>f", "<cmd>find<cr>", { desc = "Find File" })
map("n", "<leader>/", "<cmd>nohlsearch<cr>", { desc = "Clear Search" })

-- Split / window
map("n", "<leader>v", "<cmd>vsplit<cr>", { desc = "Vertical Split" })
map("n", "<leader>s", "<cmd>split<cr>", { desc = "Horizontal Split" })
map("n", "<leader>o", "<cmd>only<cr>", { desc = "Only Window" })

-- Touch comfort: Esc from insert with Ctrl+C too, and returning to normal
map("i", "<C-c>", "<Esc>", { desc = "Escape" })
map("t", "<C-c>", "<C-\\><C-n>", { desc = "Escape Terminal" })
map("n", "J", "mzJ`z", { desc = "Join Lines" })

-- Which-key discovery
map({ "n", "v" }, "<leader>?", function()
  if package.loaded["which-key"] then require("which-key").show({ global = false }) end
end, { desc = "Keybindings" })
