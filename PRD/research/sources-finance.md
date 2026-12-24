# Finance topic sources (checked 2026-12-22 from a Windows PC, User-Agent `feed-check/1.0`)

Full records: `sources-finance.json`. Every row below answered HTTP 200 with content. Paywall and trust values are judgements, not tested article by article.

Columns: kind, items (for html = link count, not articles), newest dated entry (blank = no date parsed), paywall, trust 1-5.

## economy-global

- Rhythm: **daily**
- Calendar: FOMC https://www.federalreserve.gov/monetarypolicy/fomccalendars.htm (2027: Jan 26-27, Mar 16-17, Apr 27-28, Jun 8-9, Jul 27-28, Sep 14-15, Oct 26-27, Nov 16-17); ECB https://www.ecb.europa.eu/press/calendars/mgcgc/html/index.en.html (dd/mm/yyyy text); Eurostat release atom in Notes below
- Queries: `global growth forecast revision this week` · `central bank rate decision surprise` · `world trade tariffs impact on GDP` · `oil price shock inflation outlook` · `China economy data this month` · `IMF OR OECD OR "World Bank" outlook update`
- Topic words (must/may): inflation, GDP, growth, rate, central bank, tariffs, recession, fiscal, trade, yields, PMI, currency
- Off-topic words: horoscope, sports, celebrity, recipe, box office, stock tips
- Bias: Bank and asset-manager outlooks talk their book; multilaterals lag turning points.

| Source | URL | kind | items | newest | paywall | trust |
|---|---|---|---|---|---|---|
| BIS working papers | https://www.bis.org/doclist/wppubls.rss | rss | 25 | 2026-12-15 | none | 5 |
| ECB press releases | https://www.ecb.europa.eu/rss/press.html | rss | 15 | 2026-12-21 | none | 5 |
| Federal Reserve press releases | https://www.federalreserve.gov/feeds/press_all.xml | rss | 20 | 2026-12-21 | none | 5 |
| VoxEU (CEPR) | https://cepr.org/rss/vox-content | rss | 50 | 2026-12-22 | none | 4 |
| NBER new working papers | https://www.nber.org/rss/new.xml | rss | 20 |  | none | 4 |
| BBC business: economy | https://feeds.bbci.co.uk/news/business/economy/rss.xml | rss | 24 | 2026-12-22 | none | 4 |
| Bloomberg economics | https://feeds.bloomberg.com/economics/news.rss | rss | 19 | 2026-12-22 | partial | 4 |
| FT global economy | https://www.ft.com/global-economy?format=rss | rss | 25 | 2026-12-22 | full | 4 |

## economy-india

- Rhythm: **daily**
- Calendar: RBI MPC 2026-27 https://www.rbi.org.in/scripts/BS_PressReleaseDisplay.aspx?prid=62422 (last one: 3-5 Feb 2027); the 2027-28 schedule needs a new press release (seen: not yet)
- Queries: `India GDP growth estimate latest` · `India CPI inflation print` · `RBI liquidity OR repo decision` · `India fiscal deficit OR Union Budget 2027` · `India current account OR rupee record` · `India GST collections OR IIP data`
- Topic words (must/may): India, RBI, GDP, CPI, WPI, repo, rupee, fiscal deficit, GST, IIP, capex, budget, MoSPI
- Off-topic words: IPO allotment status, horoscope, cricket, share price target, gold rate today
- Bias: Government releases frame data favourably; business dailies carry corporate advertisers and owners.

| Source | URL | kind | items | newest | paywall | trust |
|---|---|---|---|---|---|---|
| RBI press releases | https://www.rbi.org.in/pressreleases_rss.xml | rss | 10 | 2026-12-22 | none | 5 |
| RBI speeches | https://www.rbi.org.in/speeches_rss.xml | rss | 10 | 2026-12-11 | none | 5 |
| RBI notifications | https://www.rbi.org.in/notifications_rss.xml | rss | 10 | 2026-12-22 | none | 5 |
| Mint economy | https://www.livemint.com/rss/economy | rss | 35 | 2026-12-22 | partial | 4 |
| Hindu BusinessLine economy | https://www.thehindubusinessline.com/economy/feeder/default.rss | rss | 60 | 2026-12-22 | partial | 4 |
| Business Standard economy | https://www.business-standard.com/rss/economy-102.rss | rss | 35 | 2026-12-22 | partial | 4 |
| Economic Times economy | https://economictimes.indiatimes.com/news/economy/rssfeeds/1373380680.cms | rss | 50 | 2026-12-22 | partial | 4 |
| The Hindu economy | https://www.thehindu.com/business/Economy/feeder/default.rss | rss | 60 | 2026-12-22 | partial | 4 |
| ICRIER | https://icrier.org/feed/ | rss | 10 | 2026-12-21 | none | 4 |

## japan-policy

- Rhythm: **daily (MPM itself 8 times a year)**
- Calendar: BoJ MPM https://www.boj.or.jp/en/mopo/mpmsche_minu/index.htm (2027 table: Jan 21-22, Mar 17-18, Apr 27-28, ...); BoJ release schedule https://www.boj.or.jp/en/about/calendar/index.htm
- Queries: `日銀 金融政策決定会合 利上げ` · `政府 経済対策 補正予算 閣議決定` · `Bank of Japan policy rate Ueda` · `Japan budget fiscal 2027 bond issuance` · `円相場 為替介入 財務省` · `春闘 賃上げ 物価`
- Topic words (must/may): 日銀, 日本銀行, 金融政策, 利上げ, 国債, 予算, 財務省, 経済対策, 円安, Bank of Japan, BOJ, yen, JGB, fiscal
- Off-topic words: 野球, サッカー, 芸能, 天気, アニメ, 事件, sumo
- Bias: Ministry and BoJ text is the official line; Japanese press relies on official leaks. Check cabinet and PM names at run time.

| Source | URL | kind | items | newest | paywall | trust |
|---|---|---|---|---|---|---|
| Bank of Japan what's new (English) | https://www.boj.or.jp/en/rss/whatsnew.xml | rss | 45 | 2026-12-22 | none | 5 |
| 日本銀行 新着情報 | https://www.boj.or.jp/rss/whatsnew.xml | rss | 65 | 2026-12-22 | none | 5 |
| 財務省 新着情報 (MoF) | https://www.mof.go.jp/news.rss | rss | 100 | 2026-12-22 | none | 5 |
| MoF Japan (English) | https://www.mof.go.jp/english/news.rss | rss | 100 | 2026-12-22 | none | 5 |
| 内閣府 新着 (Cabinet Office) | https://www.cao.go.jp/rss/news.rdf | rss | 10 | 2026-12-22 | none | 5 |
| 首相官邸 (Prime Minister's Office) | https://www.kantei.go.jp/index-jnews.rdf | rss | 25 | 2026-12-23 | none | 5 |
| 金融庁 FSA Japan news | https://www.fsa.go.jp/fsaNewsListAll_rss2.xml | rss | 15 | 2026-12-18 | none | 5 |
| NHK 経済 | https://news.web.nhk/n-data/conf/na/rss/cat5.xml | rss | 109 | 2026-12-22 | none | 4 |
| 東洋経済オンライン | https://toyokeizai.net/list/feed/rss | rss | 20 | 2026-12-22 | partial | 4 |
| 朝日新聞 経済 | https://www.asahi.com/rss/asahi/business.rdf | rss | 30 | 2026-12-22 | partial | 4 |
| Japan Times (all) | https://www.japantimes.co.jp/feed/ | rss | 30 | 2026-12-22 | partial | 4 |
| Nikkei economy (third-party mirror assets.wor.jp) | https://assets.wor.jp/rss/rdf/nikkei/economy.rdf | rss | 30 | 2026-12-22 | partial | 3 |

## us-household-debt

- Rhythm: **weekly (hard data monthly and quarterly)**
- Calendar: G.19 release dates https://www.federalreserve.gov/releases/g19/current/default.htm ; NY Fed calendar https://www.newyorkfed.org/research/calendars/nationalecon_cal (Household Debt & Credit listed; the Q4 2026 date was not found. Usually early/mid Feb)
- Queries: `credit card delinquency rate latest quarter` · `auto loan delinquencies subprime repossessions` · `student loan default wage garnishment 2027` · `mortgage delinquency foreclosure rise` · `buy now pay later debt stress` · `household debt and credit report New York Fed`
- Topic words (must/may): household debt, credit card, delinquency, auto loan, student loan, mortgage, default, charge-off, consumer credit, HELOC, BNPL, FICO
- Off-topic words: best credit card, rewards, sign-up bonus, mortgage rates today, debt relief offer, sponsored
- Bias: Lender and comparison sites earn referral fees; advocacy groups stress distress.

| Source | URL | kind | items | newest | paywall | trust |
|---|---|---|---|---|---|---|
| NY Fed Household Debt and Credit page | https://www.newyorkfed.org/microeconomics/hhdc | html | 190 |  | none | 5 |
| NY Fed HHDC data workbook Q3 2026 | https://www.newyorkfed.org/medialibrary/interactives/householdcredit/data/xls/hhd_c_report_2026q3.xlsx | html | 1 |  | none | 5 |
| Liberty Street Economics | https://libertystreeteconomics.newyorkfed.org/feed/ | rss | 100 | 2026-12-18 | none | 5 |
| Fed G.19 consumer credit feed | https://www.federalreserve.gov/feeds/g19.xml | rss | 45 | 2026-11-12 | none | 5 |
| FRED credit card delinquency rate (DRCCLACBS) | https://fred.stlouisfed.org/graph/fredgraph.csv?id=DRCCLACBS | csv | 143 | 2026-07-01 | none | 5 |
| FRED mortgage delinquency rate (DRSFRMACBS) | https://fred.stlouisfed.org/graph/fredgraph.csv?id=DRSFRMACBS | csv | 143 | 2026-07-01 | none | 5 |
| FRED revolving consumer credit (REVOLSL) | https://fred.stlouisfed.org/graph/fredgraph.csv?id=REVOLSL | csv | 706 | 2026-10-01 | none | 5 |
| CFPB research reports | https://www.consumerfinance.gov/data-research/research-reports/feed/ | rss | 25 | 2026-12-17 | none | 5 |
| CFPB newsroom | https://www.consumerfinance.gov/about-us/newsroom/feed/ | rss | 25 | 2026-12-10 | none | 5 |
| TICAS (student debt) | https://ticas.org/feed/ | rss | 10 | 2026-12-21 | none | 3 |
| NYT Your Money | https://rss.nytimes.com/services/xml/rss/nyt/YourMoney.xml | rss | 20 | 2026-12-21 | partial | 4 |
| NerdWallet blog | https://www.nerdwallet.com/blog/feed/ | rss | 10 | 2026-12-22 | none | 3 |
| Wolf Street | https://wolfstreet.com/feed/ | rss | 10 | 2026-12-21 | none | 2 |

## gold-drivers

- Rhythm: **daily**
- Calendar: CFTC release schedule https://www.cftc.gov/MarketReports/CommitmentsofTraders/ReleaseSchedule/index.htm (COT weekly, Fri US); FOMC calendar as above
- Queries: `gold price why today real yields dollar` · `central bank gold purchases latest month` · `gold ETF inflows outflows` · `India gold import duty demand` · `China PBoC gold reserves` · `World Gold Council demand trends`
- Topic words (must/may): gold, bullion, XAU, real yields, dollar, central bank buying, ETF flows, safe haven, COMEX, MCX, import duty
- Off-topic words: gold rate today in <city>, jewellery offer, gold medal, golden, gold loan scheme ad
- Bias: World Gold Council (miners), bullion dealers and broker-funded sites lean bullish.

| Source | URL | kind | items | newest | paywall | trust |
|---|---|---|---|---|---|---|
| World Gold Council research library | https://www.gold.org/goldhub/research/library | html | 59 | 2026-07-23 | none | 3 |
| CFTC COT gold (disaggregated) | https://publicreporting.cftc.gov/resource/72hh-3qpy.json?$limit=20&$order=report_date_as_yyyy_mm_dd%20DESC&cftc_contract_market_code=088691 | json | 20 | 2026-12-16 | none | 5 |
| FRED 10y real yield (DFII10) | https://fred.stlouisfed.org/graph/fredgraph.csv?id=DFII10 | csv | 6252 | 2026-12-18 | none | 5 |
| FRED broad dollar index (DTWEXBGS) | https://fred.stlouisfed.org/graph/fredgraph.csv?id=DTWEXBGS | csv | 5470 | 2026-12-18 | none | 5 |
| gold-api.com spot XAU | https://api.gold-api.com/price/XAU | json | 8 | 2026-12-22 | none | 3 |
| Hindu BusinessLine gold | https://www.thehindubusinessline.com/markets/gold/feeder/default.rss | rss | 60 | 2026-12-22 | partial | 4 |
| Economic Times commodities | https://economictimes.indiatimes.com/markets/commodities/news/rssfeeds/1808152121.cms | rss | 50 | 2026-12-22 | partial | 4 |
| Guardian gold | https://www.theguardian.com/business/gold/rss | rss | 20 | 2026-12-22 | none | 4 |
| Investing.com commodities news | https://www.investing.com/rss/news_11.rss | rss | 10 | 2026-12-22 | none | 3 |
| FXStreet news | https://www.fxstreet.com/rss/news | rss | 30 | 2026-12-22 | none | 3 |
| FT gold | https://www.ft.com/gold?format=rss | rss | 25 | 2026-12-15 | full | 4 |

## india-foreign-investors

- Rhythm: **daily**
- Calendar: No calendar. NSDL updates each trading day; CDSL sector data fortnightly
- Queries: `FPI outflows India this month` · `foreign brokerage upgrade OR downgrade India equities` · `India overweight underweight emerging markets strategy` · `India valuation premium vs EM foreign funds` · `India bond index inclusion foreign flows` · `SEBI FPI rule change`
- Topic words (must/may): FPI, FII, foreign investors, inflows, outflows, overweight, underweight, emerging markets, MSCI, rupee, valuation
- Off-topic words: stock to buy, target price of single scrip, IPO GMP, multibagger, intraday tips
- Bias: Foreign brokers have positions and banking clients; domestic media tends to play up domestic resilience.

| Source | URL | kind | items | newest | paywall | trust |
|---|---|---|---|---|---|---|
| NSDL FPI daily trends | https://www.fpi.nsdl.co.in/web/Reports/Latest.aspx | html | 21 | 2026-11-28 | none | 5 |
| NSDL FPI calendar-year net investment | https://www.fpi.nsdl.co.in/web/Reports/Yearwise.aspx?RptType=6 | html | 20 | 2026-12-22 | none | 5 |
| CDSL FPI investment page | https://www.cdslindia.com/Publications/ForeignPortInvestor.html | html | 656 | 2026-12-21 | none | 5 |
| NSE FII/DII daily JSON | https://www.nseindia.com/api/fiidiiTradeReact | json | 2 |  | none | 5 |
| SEBI RSS | https://www.sebi.gov.in/sebirss.xml | rss | 30 | 2026-12-22 | none | 5 |
| Economic Times markets | https://economictimes.indiatimes.com/markets/rssfeeds/1977021501.cms | rss | 50 | 2026-12-22 | partial | 4 |
| Mint markets | https://www.livemint.com/rss/markets | rss | 35 | 2026-12-22 | partial | 4 |
| Business Standard markets | https://www.business-standard.com/rss/markets-106.rss | rss | 35 | 2026-12-22 | partial | 4 |
| Hindu BusinessLine markets | https://www.thehindubusinessline.com/markets/feeder/default.rss | rss | 60 | 2026-12-22 | partial | 4 |
| CNBC Asia | https://www.cnbc.com/id/19832390/device/rss/rss.html | rss | 30 | 2026-12-22 | none | 4 |

## private-equity-niches

- Rhythm: **every-2-days (a new niche shows weekly at most)**
- Calendar: none found
- Queries: `private equity new sector roll-up 2027` · `private equity moving into niche first fund` · `continuation vehicles secondaries new asset class` · `private equity sports OR insurance OR accounting firms OR services` · `India private equity new sector deal` · `specialist fund first close niche strategy`
- Topic words (must/may): private equity, buyout, roll-up, first close, fundraise, secondaries, continuation fund, private credit, infrastructure, platform, add-on, niche
- Off-topic words: crypto presale, penny stock, job vacancy, webinar, awards shortlist
- Bias: Trade press is funded by managers and vendors; lobby groups argue for the industry.

| Source | URL | kind | items | newest | paywall | trust |
|---|---|---|---|---|---|---|
| Private Equity Wire | https://privateequitywire.com/feed/ | rss | 100 | 2026-12-22 | none | 3 |
| AltAssets | https://www.altassets.net/feed | rss | 10 | 2026-12-22 | none | 3 |
| Alternative Credit Investor | https://alternativecreditinvestor.com/feed/ | rss | 10 | 2026-12-22 | none | 3 |
| Private Funds CFO | https://www.privatefundscfo.com/feed/ | rss | 10 | 2026-12-21 | partial | 3 |
| American Investment Council | https://www.investmentcouncil.org/feed/ | rss | 10 | 2026-12-17 | none | 3 |
| McKinsey insights | https://www.mckinsey.com/insights/rss | rss | 50 | 2026-12-18 | none | 3 |
| Entrackr (India deals) | https://entrackr.com/rss | rss | 50 | 2026-12-22 | none | 3 |
| Economic Times funding | https://economictimes.indiatimes.com/tech/funding/rssfeeds/78570561.cms | rss | 50 | 2026-12-22 | partial | 4 |
| NYT DealBook | https://rss.nytimes.com/services/xml/rss/nyt/DealBook.xml | rss | 20 | 2026-12-22 | partial | 4 |
| FT private equity | https://www.ft.com/private-equity?format=rss | rss | 25 | 2026-12-19 | full | 4 |

## hedge-funds

- Rhythm: **every-2-days**
- Calendar: 13F filings cluster around 45 days after quarter end (next about mid-Feb 2027; rule not re-checked, UNVERIFIED). CFTC TFF weekly
- Queries: `hedge fund positioning this week prime brokerage note` · `hedge funds record short OR long` · `multi-strategy pod shop returns 2026` · `hedge fund 13F new positions quarter` · `macro hedge funds bet yen OR gold OR rates` · `hedge fund launch closure 2027`
- Topic words (must/may): hedge fund, multistrategy, macro, long/short, short interest, leverage, 13F, positioning, AUM, redemptions, prime broker
- Off-topic words: hedging your bets, garden, mutual fund SIP, trading course, signals
- Bias: 13F is long-only US listed and up to 45 days old; return figures are self-reported; MFA is a lobby.

| Source | URL | kind | items | newest | paywall | trust |
|---|---|---|---|---|---|---|
| Hedgeweek | https://hedgeweek.com/feed/ | rss | 100 | 2026-12-22 | partial | 3 |
| Opalesque | https://www.opalesque.com/rss.xml | rss | 20 | 2026-12-22 | partial | 3 |
| Insider Monkey | https://www.insidermonkey.com/blog/feed/ | rss | 20 | 2026-12-22 | none | 2 |
| Pensions & Investments (all) | https://www.pionline.com/arc/outboundfeeds/rss/ | rss | 100 | 2026-12-22 | partial | 4 |
| SEC EDGAR latest 13F-HR | https://www.sec.gov/cgi-bin/browse-edgar?action=getcurrent&type=13F-HR&output=atom | atom | 16 | 2026-12-22 | none | 5 |
| SEC EDGAR submissions JSON (example CIK 0001067983) | https://data.sec.gov/submissions/CIK0001067983.json | json | 24 | 2026-12-21 | none | 5 |
| CFTC TFF positions | https://publicreporting.cftc.gov/resource/gpe5-46if.json?$limit=20&$order=report_date_as_yyyy_mm_dd%20DESC | json | 20 | 2026-12-16 | none | 5 |
| MFA (Managed Funds Association) | http://www.mfaalts.org/feed/ | rss | 10 | 2026-12-20 | none | 3 |
| FT hedge funds | https://www.ft.com/hedge-funds?format=rss | rss | 25 | 2026-12-22 | full | 4 |

## bank-broker-releases

- Rhythm: **daily**
- Calendar: none
- Queries: `bank launches new investment product India this week` · `brokerage launches new feature OR platform` · `new ETF OR fund NFO launch India` · `investment bank new research report outlook 2027` · `structured note OR private credit product launch wealth` · `GIFT City new product launch`
- Topic words (must/may): launch, introduces, unveils, new fund, NFO, ETF, outlook, report, whitepaper, research, platform
- Off-topic words: appoints, award, CSR, branch opening, quarterly results, dividend, holiday calendar
- Bias: Everything here is the seller talking about its own product or view.

| Source | URL | kind | items | newest | paywall | trust |
|---|---|---|---|---|---|---|
| ING Think | https://think.ing.com/rss/ | rss | 10 | 2026-12-22 | none | 3 |
| Amundi Research Center | https://research-center.amundi.com/rss.xml | rss | 10 | 2026-12-21 | none | 3 |
| BNP Paribas AM Viewpoint | https://viewpoint.bnpparibas-am.com/feed/ | rss | 10 | 2026-12-22 | none | 3 |
| Standard Chartered | https://www.sc.com/en/feed/ | rss | 10 | 2026-12-21 | none | 3 |
| Blackstone news | https://www.blackstone.com/news/feed/ | rss | 10 | 2026-12-15 | none | 3 |
| Zerodha Z-Connect | https://zerodha.com/z-connect/feed | rss | 50 | 2026-12-21 | none | 3 |
| NSE circulars | https://nsearchives.nseindia.com/content/RSS/Circulars.xml | rss | 38 | 2026-12-22 | none | 5 |
| SEC new fund filings 485APOS | https://www.sec.gov/cgi-bin/browse-edgar?action=getcurrent&type=485APOS&output=atom | atom | 40 | 2026-12-22 | none | 5 |
| PR Newswire banking and financial services | https://www.prnewswire.com/rss/financial-services-latest-news/banking-financial-services-list.rss | rss | 20 | 2026-12-22 | none | 3 |
| GlobeNewswire product announcements | https://www.globenewswire.com/RssFeed/subjectcode/27-Product%20Services%20Announcement/feedTitle/GlobeNewswire%20-%20Product%20Services%20Announcement | rss | 20 | 2026-12-22 | none | 3 |
| Finextra headlines | https://www.finextra.com/rss/headlines.aspx | rss | 51 | 2026-12-22 | none | 3 |
| finews English | https://www.finews.com/news/english-news?format=feed&type=rss | rss | 19 | 2026-12-22 | none | 3 |

## employment

- Rhythm: **every-2-days (big prints monthly)**
- Calendar: BLS https://www.bls.gov/schedule/news_release/empsit.htm and https://www.bls.gov/schedule/news_release/bls.ics ; ONS RSS https://www.ons.gov.uk/releasecalendar?rss&release-type=type-upcoming ; India MoSPI calendar page is script-rendered, UNVERIFIED
- Queries: `India PLFS unemployment rate latest` · `India hiring trends layoffs IT sector` · `US jobs report payrolls revision` · `AI effect on entry level jobs study` · `Japan job openings ratio wages 有効求人倍率` · `global layoffs announcements this week`
- Topic words (must/may): jobs, employment, unemployment, payrolls, hiring, layoffs, wages, labour, workforce, PLFS, EPFO, vacancies, 雇用, 賃金
- Off-topic words: vacancy apply now, admit card, sarkari result, exam date, resume tips
- Bias: Job sites and staffing firms see only their own listings; official series are revised.

| Source | URL | kind | items | newest | paywall | trust |
|---|---|---|---|---|---|---|
| BLS Employment Situation | https://www.bls.gov/feed/empsit.rss | atom | 12 | 2026-12-04 | none | 5 |
| US Department of Labor releases | https://www.dol.gov/rss/releases.xml | rss | 10 | 2026-12-21 | none | 5 |
| FRED unemployment rate (UNRATE) | https://fred.stlouisfed.org/graph/fredgraph.csv?id=UNRATE | csv | 947 | 2026-11-01 | none | 5 |
| FRED payrolls (PAYEMS) | https://fred.stlouisfed.org/graph/fredgraph.csv?id=PAYEMS | csv | 1055 | 2026-11-01 | none | 5 |
| FRED initial jobless claims (ICSA) | https://fred.stlouisfed.org/graph/fredgraph.csv?id=ICSA | csv | 3128 | 2026-12-12 | none | 5 |
| Indeed Hiring Lab | https://hiringlab.indeed.com/feed/ | rss | 10 | 2026-12-17 | none | 3 |
| 厚生労働省 MHLW news | https://www.mhlw.go.jp/stf/news.rdf | rss | 162 | 2026-12-22 | none | 5 |
| Economic Times jobs | https://economictimes.indiatimes.com/jobs/rssfeeds/107115.cms | rss | 50 | 2026-12-19 | partial | 4 |
| ONS release calendar | https://www.ons.gov.uk/releasecalendar?rss | rss | 10 | 2026-12-22 | none | 5 |
| FT employment | https://www.ft.com/employment?format=rss | rss | 25 | 2026-12-19 | full | 4 |
| Guardian work and careers | https://www.theguardian.com/money/work-and-careers/rss | rss | 20 | 2026-12-22 | none | 4 |

## financial-stability

- Rhythm: **weekly**
- Calendar: FOMC / ECB calendars as above; Bank of England Financial Stability Report date UNVERIFIED
- Queries: `financial stability report 2026 warns` · `private credit risk regulators warn` · `bank stress OR liquidity squeeze this week` · `nonbank leverage basis trade risk` · `RBI financial stability report` · `sovereign debt market stress`
- Topic words (must/may): financial stability, systemic risk, leverage, liquidity, stress test, contagion, non-bank, capital, default, private credit, FSB, macroprudential
- Off-topic words: appointment, recruitment, cyber awareness week, holiday notice
- Bias: Regulators are cautious in wording; industry bodies play down risks that invite rules.

| Source | URL | kind | items | newest | paywall | trust |
|---|---|---|---|---|---|---|
| RBI press releases | https://www.rbi.org.in/pressreleases_rss.xml | rss | 10 | 2026-12-22 | none | 5 |
| 金融庁 FSA Japan news | https://www.fsa.go.jp/fsaNewsListAll_rss2.xml | rss | 15 | 2026-12-18 | none | 5 |
| BIS FSI publications | https://www.bis.org/doclist/bis_fsi_publs.rss | rss | 20 | 2026-12-21 | none | 5 |
| FSB | https://www.fsb.org/feed/ | rss | 10 | 2026-12-15 | none | 5 |
| BoE publications | https://www.bankofengland.co.uk/rss/publications | rss | 50 | 2026-12-18 | none | 5 |
| ECB working papers | https://www.ecb.europa.eu/rss/wppub.html | rss | 15 | 2026-12-21 | none | 5 |
| Fed FEDS Notes | https://www.federalreserve.gov/feeds/feds_notes.xml | rss | 15 | 2026-12-15 | none | 5 |
| FRED St. Louis Fed Financial Stress Index (STLFSI4) | https://fred.stlouisfed.org/graph/fredgraph.csv?id=STLFSI4 | csv | 1720 | 2026-12-11 | none | 5 |
| Risk.net | https://www.risk.net/feeds/rss | rss | 50 | 2026-12-22 | full | 4 |
| Bank Underground | https://bankunderground.co.uk/feed/ | rss | 10 | 2026-12-18 | none | 4 |

## quant-finance

- Rhythm: **daily on weekdays for arXiv; review weekly**
- Calendar: none (arXiv announces Sunday-Thursday US evenings; not re-checked, UNVERIFIED)
- Queries: `new factor investing paper 2026` · `machine learning asset pricing out-of-sample` · `market microstructure new research India` · `options volatility modelling new method` · `backtest overfitting replication study` · `portfolio construction new approach arXiv`
- Topic words (must/may): factor, momentum, volatility, portfolio, backtest, alpha, pricing, stochastic, microstructure, risk model, machine learning, arbitrage
- Off-topic words: crypto signals, get rich, guaranteed returns, forex robot, course discount
- Bias: Vendors of courses, strategies and ETFs write much of the blog layer; published alphas decay.

| Source | URL | kind | items | newest | paywall | trust |
|---|---|---|---|---|---|---|
| arXiv q-fin new | https://rss.arxiv.org/rss/q-fin | rss | 58 | 2026-12-22 | none | 4 |
| arXiv API q-fin | https://export.arxiv.org/api/query?search_query=cat:q-fin.*&sortBy=submittedDate&sortOrder=descending&max_results=20 | atom | 20 | 2026-12-21 | none | 4 |
| Quantocracy | https://www.quantocracy.com/feed/ | rss | 10 | 2026-12-22 | none | 2 |
| Alpha Architect | https://alphaarchitect.com/feed/ | rss | 5 | 2026-12-21 | none | 2 |
| Quantpedia | https://quantpedia.com/feed/ | rss | 10 | 2026-12-22 | partial | 2 |
| Quant Stack Exchange | https://quant.stackexchange.com/feeds | atom | 30 | 2026-12-22 | none | 2 |
| QuantInsti blog | https://blog.quantinsti.com/rss/ | rss | 15 | 2026-12-16 | none | 2 |
| Fed FEDS working papers | https://www.federalreserve.gov/feeds/feds.xml | rss | 15 | 2026-12-17 | none | 5 |

## Institutions' own research and insight feeds (44, all valid RSS/Atom)

| Institution | URL | items | newest |
|---|---|---|---|
| Federal Reserve: FEDS | https://www.federalreserve.gov/feeds/feds.xml | 15 | 2026-12-17 |
| Federal Reserve: FEDS Notes | https://www.federalreserve.gov/feeds/feds_notes.xml | 15 | 2026-12-15 |
| Federal Reserve: IFDP | https://www.federalreserve.gov/feeds/ifdp.xml | 15 | 2026-12-21 |
| Federal Reserve: speeches | https://www.federalreserve.gov/feeds/speeches.xml | 15 | 2026-12-18 |
| NY Fed: Liberty Street | https://libertystreeteconomics.newyorkfed.org/feed/ | 100 | 2026-12-18 |
| St. Louis Fed: blog entries | https://www.stlouisfed.org/on-the-economy/rss | 50 | 2026-12-22 |
| SF Fed | https://www.frbsf.org/feed/ | 10 | 2026-12-16 |
| Atlanta Fed: macroblog | https://www.atlantafed.org/rss/macroblog | 15 | 2026-12-17 |
| Atlanta Fed: GDPNow | https://www.atlantafed.org/RSS/GDPNow | 15 | 2026-12-17 |
| ECB blog | https://www.ecb.europa.eu/rss/blog.html | 15 | 2026-12-21 |
| ECB working papers | https://www.ecb.europa.eu/rss/wppub.html | 15 | 2026-12-21 |
| BoE publications | https://www.bankofengland.co.uk/rss/publications | 50 | 2026-12-18 |
| BoE speeches | https://www.bankofengland.co.uk/rss/speeches | 50 | 2026-12-18 |
| Bank Underground | https://bankunderground.co.uk/feed/ | 10 | 2026-12-18 |
| Bank of Japan (en) | https://www.boj.or.jp/en/rss/whatsnew.xml | 45 | 2026-12-22 |
| RBI speeches | https://www.rbi.org.in/speeches_rss.xml | 10 | 2026-12-11 |
| BIS working papers | https://www.bis.org/doclist/wppubls.rss | 25 | 2026-12-15 |
| BIS central bankers' speeches | https://www.bis.org/doclist/cbspeeches.rss | 50 | 2026-12-18 |
| BIS FSI | https://www.bis.org/doclist/bis_fsi_publs.rss | 20 | 2026-12-21 |
| Bank of Canada working papers | https://www.bankofcanada.ca/content_type/working-papers/feed/ | 10 | 2026-12-01 |
| RBA research discussion papers | https://www.rba.gov.au/rss/rss-cb-rdp.xml | 1 | 2026-12-16 |
| RBA Bulletin | https://www.rba.gov.au/rss/rss-cb-bulletin.xml | 2 | 2026-11-26 |
| Bundesbank | https://www.bundesbank.de/service/rss/en/633312/feed.rss | 10 | 2026-12-21 |
| Banca d'Italia | https://www.bancaditalia.it/util/index.rss.html?lingua=en | 50 | 2026-12-22 |
| Swiss National Bank papers | https://www.snb.ch/public/en/rss/papers | 20 | 2026-12-17 |
| Norges Bank working papers | https://www.norges-bank.no/en/rss-feeds/Working-Papers---Norges-Bank/ | 5 | 2026-12-22 |
| NBER | https://www.nber.org/rss/new.xml | 20 |  |
| CEPR VoxEU | https://cepr.org/rss/vox-content | 50 | 2026-12-22 |
| VoxDev | https://voxdev.org/rss.xml | 20 | 2026-12-17 |
| ICRIER | https://icrier.org/feed/ | 10 | 2026-12-21 |
| Bruegel | https://www.bruegel.org/rss.xml | 10 | 2026-08-19 |
| Pew Research | https://www.pewresearch.org/feed/ | 100 | 2026-12-22 |
| FSB | https://www.fsb.org/feed/ | 10 | 2026-12-15 |
| CFPB research | https://www.consumerfinance.gov/data-research/research-reports/feed/ | 25 | 2026-12-17 |
| Indeed Hiring Lab | https://hiringlab.indeed.com/feed/ | 10 | 2026-12-17 |
| ING Think | https://think.ing.com/rss/ | 10 | 2026-12-22 |
| RBC Thought Leadership | https://thoughtleadership.rbc.com/feed/ | 99 | 2026-10-29 |
| Standard Chartered | https://www.sc.com/en/feed/ | 10 | 2026-12-21 |
| Amundi Research | https://research-center.amundi.com/rss.xml | 10 | 2026-12-21 |
| BNP Paribas AM Viewpoint | https://viewpoint.bnpparibas-am.com/feed/ | 10 | 2026-12-22 |
| Blackstone insights | https://www.blackstone.com/insights/feed/ | 10 | 2026-12-21 |
| McKinsey insights | https://www.mckinsey.com/insights/rss | 50 | 2026-12-18 |
| Zerodha Z-Connect | https://zerodha.com/z-connect/feed | 50 | 2026-12-21 |
| Zerodha Varsity | https://zerodha.com/varsity/feed/ | 15 | 2026-12-22 |

HTML-only research pages that answered 200 (no feed found): https://www.goldmansachs.com/insights · https://www.morganstanley.com/insights · https://www.jpmorgan.com/insights/research · https://www.ubs.com/global/en/investment-bank/insights-and-data.html · https://www.blackrock.com/corporate/insights/blackrock-investment-institute/insights · https://www.kkr.com/insights · https://www.apollo.com/insights-news/insights · https://www.preqin.com/insights

## Notes for the builder

- Extra calendar feed: Eurostat pre-announcements (atom, 11 items, 2026-12-18) https://ec.europa.eu/eurostat/en/search?p_p_id=estatsearchportlet_WAR_estatsearchportlet&_estatsearchportlet_WAR_estatsearchportlet_collection=CAT_PREREL&p_p_lifecycle=2&p_p_resource_id=atom
- Extra India brokerage/news search: Google News RSS `https://news.google.com/rss/search?q=<query>+when:2d&hl=en-IN&gl=IN&ceid=IN:en` returned 100 items once and HTTP 429 twice in this session. Japanese: `hl=ja&gl=JP&ceid=JP:ja` (100 items). Use as a fallback, one call at a time, with back-off.
- Parser needs: redirects (several feeds move host), gzip, items with no date (NBER), future-dated entries (Bank of Canada lists events dated 2027-12-22: clamp to now), Japanese text, very large feeds (Eurostat statistics update: 1,854 items).
- Fail a feed on "newest too old", not just on HTTP status. Stale but answering 200: moneycontrol RSS (2024-04), feeds.a.dj.com (2025-01), www3.nhk.or.jp (2026-08), investing.com commodities_Metals (2026-08), cepr.org/rss.xml (2024-04; use /rss/vox-content), hfr.com (2020).
- Refused plain clients (dropped): IMF, OECD, PIIE, SSRN, PitchBook, ILOSTAT, METI, AEI, Chatham House, ADB, Man, Carlyle (403). PEI, PE Hub, Buyouts feeds redirect to a registration page. GDELT returned 429 on the one try.

## Sources

The tables above are the links. Also used: https://www.rbi.org.in/scripts/BS_PressReleaseDisplay.aspx?prid=62422 , https://www.newyorkfed.org/research/calendars/nationalecon_cal

## Not settled

- India official statistics (MoSPI releases and calendar, PLFS, EPFO payroll): pages are script-rendered or 404; no working feed. PIB RSS answered but redirected to Hindi, so it was left out. Employment in India rests on news plus web search. UNVERIFIED whether MoSPI has a usable API.
- No free structured feed of foreign brokerages' India views; news feeds plus queries only.
- "New products" from banks and brokers: no Indian bank product-release feed found; NSE circulars, PR Newswire and search cover it. AMFI new fund offers not checked beyond the home page.
- Python on this PC failed certificate verification for ECB, Bundesbank, Banca d'Italia and SNB; curl succeeded. UNVERIFIED on Android (missing intermediate certificate is a possible cause).
- NSE JSON and BLS may block the phone: both treat non-browser clients unevenly (BLS .ics: 403 to curl, 200 to Python).
- SEC asks for a contact in the User-Agent. A plain one worked today; the app would need the owner's decision on which contact to send.
- Feeds were tested from this PC, not from the phone or from an Indian mobile network.
- Release terms of use of each feed (automated reading) were not reviewed.
