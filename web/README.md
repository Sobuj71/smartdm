# SmartDM Web (Cloudflare Workers)

লিংক পেস্ট করে ব্রাউজারেই মাল্টি-কানেকশনে ডাউনলোড (Chrome/Edge)।

## Deploy (Cloudflare Workers Builds)
1. Cloudflare → Workers & Pages → Create → Import a repository → `Sobuj71/smartdm`
2. Root directory: `web`
3. Deploy command: `npx wrangler deploy`
4. Deploy চাপুন।

লোকাল: `cd web && npm install && npx wrangler dev`  |  টেস্ট: `npm test`

## নিরাপত্তা
- প্রক্সি শুধু http/https পোর্ট 80/443; localhost/প্রাইভেট IP ব্লক; অন্য সাইট থেকে (cross-site) ব্যবহার বন্ধ।
- ফাইল সার্ভারে জমা হয় না, সরাসরি স্ট্রিম হয়।
- অপব্যবহার ঠেকাতে Cloudflare ড্যাশবোর্ডে Rate limiting রুল যোগ করুন (`/api/dl`)।

## ভিজিটর ও ব্যবহারের হিসাব (/stats)
- সাইট ভিজিট, ডাউনলোড আর অ্যাপের দৈনিক নামহীন সংকেত Cloudflare D1 ডাটাবেজ `smartdm-stats-db` গুনে রাখে (টেবিল নিজে থেকে তৈরি হয়)। কোনো IP বা ব্যক্তিগত তথ্য জমা থাকে না।
- পাতাটা খুলতে Cloudflare → Workers & Pages → smartdm → Settings → Variables and Secrets → Add → Type: Secret, নাম `STATS_PASSWORD`, মান আপনার পাসওয়ার্ড → Deploy। এটা না থাকলে /stats বন্ধ থাকে।
- পাঁচবার ভুল পাসওয়ার্ড দিলে ১৫ মিনিট বন্ধ থাকে।
