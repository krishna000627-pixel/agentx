# AgentX changelog

Concise summary of the current AgentX release per channel. Full history stays on [GitHub Releases](https://github.com/krishna000627-pixel/agentx/releases).

## 3.0.0-beta.62 (beta) · 2027-01-01

1. Added native AgentX Mission Hall as the 3rd option right after Accounts in the drawer menu, with Daily, Active, and Rewards tabs and category % filters (35% Earning, 25% New Apps & Fun, 25% Automation, 15% Life Utility)
2. Mission Hall refreshes once per day automatically (with a local cache, manual Refresh button, and 6 curated offline fallback missions), lets you bookmark/dismiss/accept missions, tracks IRL deliverables when marking done, and unlocks category-matched reward prompts with one-tap Launch Reward Prompt
3. Added Builder XP, Levels, and a forgiving Daily Build Streak (1-day freeze) inside Mission Hall — earning XP from accepting/completing missions, starting Bucket List batches (+5 XP per item), and passing CI builds (+25 XP)
4. Cleaned up Bucket List and New Chat: removed the 'Brainstorm ideas' chip from empty chats, removed 'Select all / Clear all' from Bucket List & Ideas sheets, added an '+ Add item' button inside Bucket List, and auto-hid already-completed ('Sent') items so only remaining tasks show
5. Stopped duplicating Plan and Ideas during active project Plan Mode so Plan Mode emits only a single Bucket List until you tap Start building, and filtered out already-completed items when starting a batch
