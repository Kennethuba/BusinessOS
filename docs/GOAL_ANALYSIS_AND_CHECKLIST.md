# BusinessOS: Goal analysis and growth checklist

Written 7 December 2026 against build 43 (commit 575573c). Findings come from reading the code, not from running the app on a phone. Anything marked "not verified" still needs a screenshot test.

## 1. Does the app reach the goal?

Goal: one offline Android app where each company is exactly one business (Auto garage or Kariakor leather stall) with its own data, run by staff with PINs, with backup, reports, and updates that keep data.

| Goal | Verdict |
|---|---|
| Install and update without losing data | Yes. One fixed signing key, release `build-N`, in-app updater. Not yet safe against a bad update (no automatic backup before update). |
| Separate companies, separate data | Yes at database level (every query filters by business). Setup wizard offers Garage or Stall. |
| Leather stall: buy, make, sell, count, account | Mostly. Core flows exist. Client orders, supplier bills and layaway accounting are the gaps. |
| Auto garage: job card to money in the bank | Not yet. Parts used are not billed and not costed (see 3). |
| Staff PINs and roles | Yes (Owner, Manager, Cashier, Viewer). No Mechanic role or per-mechanic report. |
| Backup and restore | Exists. Restore needs hardening (see 5). |
| English plus one substitute language | Done through `tr()` in code. No resource-file translation yet. |
| Business assistant | Built (build 43). Needs a paid Claude API key. Not yet tested on a phone. |
| Release-ready | No. Needs own signing key, production applicationId, tests on real phones. |

Conclusion: the leather stall is close to usable for daily trade. The garage is not ready to trust with real money until the garage fixes below are done.

## 2. Shared gaps (both businesses)

1. Suppliers do not work as a ledger. `adjustPayable` is never called, so supplier balances stay at zero, Accounts Payable ageing is always empty, and a credit purchase posts to Accounts Payable but cannot be tied to a supplier or paid off. Fix: supplier on every credit purchase, "Pay supplier" form (Dr 2010, Cr cash/M-Pesa/bank), bill-wise list.
2. Credit sales (deni) keep only a customer balance. Ageing shows everything as "current". Fix: per-sale outstanding with payments allocated to the oldest bill first, real 30/60/90 ageing.
3. Layaway payments and deposits are not posted to the journal. Money received is not in the books. Fix: post deposit to cash and liability, release on delivery.
4. Posting silently skips when an account is missing. Fix: fail loudly or recreate default accounts, then post.
5. Forms close before the result is known (new item, buy stock, accounting forms). Errors can be lost. Fix: close only on success, as Make stock already does.
6. Restore: runs on the main thread (can freeze), and a failed restore leaves a closed database. Fix: restore in the background, validate first, keep the old file until the new one opens.
7. No automatic backup before an update or restore.
8. Company type: Home allows both sales and job orders at once. Decide: exactly one type per company (cleaner) or allow both (current).
9. The old Installation Guide (`MANUAL_AND_INSTALLATION_GUIDE.md`) still describes the 3D shield, subscription tiers and the 3D inspector. It is out of date.
10. Release signing uses a debug key that is public in the repository. Fine while testing, not for a store release.

## 3. Garage process, step by step

| Step | State |
|---|---|
| Intake (plate, make, model, owner, phone, complaint) | Works (`createJobCard`). Duplicate plate handling not verified. |
| Estimate and customer approval (WhatsApp) | Works. |
| Add parts from stock | Stock goes down and a movement is written. No journal entry: no COGS, no inventory relief. |
| Add labour | Works as a job amount (not stock, correct). |
| Move stages, assign mechanic | Works. Assignee defaults to whoever created the job. No Mechanic role. |
| Invoice at INVOICED stage | Only the labour line is invoiced. Parts are missing from the invoice, so parts are given free. Biggest garage bug. |
| Customer on invoice | Invoice is created without linking a customer record. |
| Payment | Invoice payment works (validated against balance). |
| Release the vehicle | Stage DELIVERED can be reached with the invoice unpaid. No warning. |
| Reports | Ageing for invoices, P&L. No jobs-per-mechanic, profit-per-job or parts-used report. |
| Vehicle history by plate | Works. |

Garage fixes, in order:
1. Add parts to the invoice at selling price and post cost of parts (Dr 5010 COGS, Cr 1300 Inventory) when the invoice is made.
2. Block or warn on delivery while a balance is due.
3. Link the invoice to a customer record.
4. Block negative stock for parts unless allowed.
5. Mechanic role, job profit and per-mechanic report.
6. Cancel a job: restore parts, reverse invoice.

Questions a garage owner will ask that the app cannot yet answer: how much profit did this job make, which jobs are waiting for parts, who owes me for released cars, how much did each mechanic bring in.

## 4. Leather stall process, step by step

| Step | State |
|---|---|
| Items with sizes (dropdown), retail and wholesale prices | Works. |
| Buy leather in sq ft with hide sizes, soles, laces; cash, M-Pesa, bank, credit | Works. Weighted average cost. Credit purchase has no supplier (see 2.1). |
| Recipes (BOM) and Make stock with scrap, labour and other costs | Works. Finished pairs costed from materials plus costs minus scrap. |
| Client order (30 pairs size 44 for a school) with deposit and delivery | Missing. A "production" job order exists but is not linked to Make stock, deposit, balance, delivery or a sale. |
| Shop order (make for stock) | Works through Make stock (no order record). |
| Sell: price level, size, split payment, M-Pesa, credit | Works. Credit sale needs a customer. Choosing which bank for a sale: not yet. |
| Void a sale | Works, reverses the real accounts used. |
| Layaway | Works as a record, not posted (see 2.3). |
| Stock count and history | Works. |
| Accounts: receive money, expenses by type, banks, cash-up, P&L | Works. |
| Sell leather scraps or offcuts | Possible as a normal item. |

Leather fixes, in order:
1. Client order object: customer, items and sizes, quantity, price, deposit, due date, status. Link to Make stock, then to delivery and a sale that uses the deposit.
2. Supplier bills and supplier payments (2.1).
3. Bill-wise customer credit (2.2).
4. Layaway postings.
5. Stock grouping by category.
6. Sale: choose the bank account.

## 5. Errors and questions: what each situation should do

| Situation | Expected behaviour | State |
|---|---|---|
| Sell more than stock | Block with the available quantity; owner can allow negative per business | Works |
| Sell a size not in stock | Block, list sizes that have stock | Partly |
| Make stock without enough material | Show shortage in the form | Works |
| Duplicate item name | Reject | Works |
| Payment larger than balance | Reject | Works for invoices and credit |
| Credit sale without customer | Reject | Works |
| Count differs from book (cash, M-Pesa) | Explain over/under and post to Cash Shortage or Other Income | Works |
| Wrong entry | Void with reversal, never delete | Works |
| Wrong PIN many times | Lockout with back-off | Works (LockoutPolicy) |
| App crash | Saved to `last_crash.txt` | Works. No screen to view or share it. Add "Share crash report". |
| No internet | Everything works except update and assistant, with a plain message | Works |
| Update fails or Play Protect blocks | Tell the owner to tap "Install anyway" | Message only |
| Restore a bad file | Check before replacing, keep old data | Needs hardening |
| Phone lost | Backup file outside the phone | Owner must share the backup file; add a reminder |

## 6. Installation and update checklist (owner steps)

First install
- [ ] Open the latest release page on GitHub and download `BusinessOS.apk`.
- [ ] Allow installs from your browser or Files app when asked.
- [ ] If Play Protect warns, tap More details, then Install anyway.
- [ ] Open the app. Check More, App update shows the build number you expect.
- [ ] Create the owner account with a 4-digit PIN. Write the PIN down somewhere safe.
- [ ] Create the company: choose Auto garage or Leather stall, name, phone, logo.
- [ ] Add your own accounts: opening cash, M-Pesa, each bank (Accounts, Add bank).
- [ ] Add staff with their own PINs and roles.
- [ ] Take a first backup and send it to yourself (WhatsApp or email).

Leather stall setup
- [ ] Add materials as items (leather in sq ft, soles, laces, glue) with unit and cost.
- [ ] Add finished products with sizes and retail and wholesale prices.
- [ ] Add one recipe per product (Stock, Recipe).
- [ ] Buy opening stock with Buy stock (do not type opening stock as capital).
- [ ] Make one test batch, then undo or count to check numbers.
- [ ] Record one test sale, one credit sale, one expense; look at the Cashbook.

Garage setup
- [ ] Add spare parts as items with cost and price.
- [ ] Add mechanics as staff.
- [ ] Open one test job card through to payment. Check the invoice shows parts. (Today it does not: do not use real jobs until fixed.)

Every day
- [ ] Record sales and expenses as they happen.
- [ ] End of day: count cash and M-Pesa in Accounts, resolve any difference.
- [ ] Take a backup if anything big happened.

Every week
- [ ] Count a few fast-moving items against the book.
- [ ] Check who owes you and follow up.
- [ ] Check low stock.

Every month
- [ ] Profit and Loss. Check each expense type looks right.
- [ ] Share a backup file off the phone.

Updating
- [ ] Take a backup first and send it to yourself.
- [ ] More, App update, Download, Install. Same signing key keeps your data.
- [ ] After install: check the build number, open Accounts, open Stock, record a test entry.
- [ ] If something is wrong: do not reinstall. Share the screenshot and the crash report.
- [ ] Only if data is lost: restore the backup.

## 7. Growth checklist (what to build, in order)

Stage 1: safe to trade (next)
- [x] Garage: parts on invoice plus cost posting, customer link (done, build 45). Delivery warning: not done.
- [x] Suppliers ledger and supplier payment (done, build 45). Still balance-only per supplier, not per bill.
- [x] Layaway postings (done, build 45). Sale is recognised when paid in full.
- [x] Restore runs off the main thread and restarts cleanly after a rollback (done, build 45). Automatic backup before update: not done.
- [~] Forms close only on success: Buy stock and layaway done; item and accounting forms still to do.

Stage 2: daily comfort
- [ ] Client orders for leather, linked to Make stock and sale.
- [ ] Bill-wise customer credit with real ageing.
- [ ] Choose bank on sale. Stock categories.
- [ ] Share crash report. Refresh the old manual.

Stage 3: grow to many staff and branches
- [ ] Mechanic role and per-mechanic report, job profit report.
- [x] Full reports screen with any period, 16 reports and a summary (build 45). Needs checking with real data.
- [ ] Second language resource files.

Stage 4: release
- [ ] Own signing key, final applicationId, Play-ready bundle.
- [ ] UI tests on real phones (small and large screens).
- [ ] Assistant: separate server so owners do not paste a key.
- [ ] eTIMS and fingerprint (out of version 1).

## 8. Update, December 2026

Done and tested:
- [x] Sales now book the cost of goods and take it back on a void. Before this, profit was overstated and stock in the books drifted. Older sales are repaired automatically.
- [x] Stock counts post to Stock Loss and Gain. Spare parts post their cost when used on a job.
- [x] Expenses can be unpaid bills (pay later) owed to a supplier.
- [x] Books check report: proves debits equal credits, balances match entries, stock, customers and suppliers match the books.
- [x] Unpaid bills by age (bill-wise customer credit) and Purchases reports.
- [x] Automatic safety copy of the data before an app update.
- [x] Customer relations (CRM): customer list with spending and last purchase, segments (owing, best, not back in 60 days, not bought yet, follow-up due, birthdays), notes and follow-ups, message templates, one-tap WhatsApp, SMS, email, Facebook Messenger, Instagram and TikTok links.

Still open: delivery warning, per-bill supplier ledger, bank choice on sale, stock categories, client orders for leather, Mechanic role, crash report sharing.
