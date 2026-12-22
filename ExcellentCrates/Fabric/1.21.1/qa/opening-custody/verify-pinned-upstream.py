"""Small read-only ABI assertions against the exact pinned, public vendor runtime binaries."""
import hashlib,re,subprocess,sys
from pathlib import Path
excellent=Path(sys.argv[1])
night=Path(sys.argv[2])
assert hashlib.sha256(excellent.read_bytes()).hexdigest()=="7ce3377f9f214c629fb4bf15fb2d5a617a4c4fa6d4988c209324a9867e2965fb"
assert hashlib.sha256(night.read_bytes()).hexdigest()=="b2fba31ef18372657b249af634ca8c656cdce3f435c2dac1c90175401a36cc05"
def dump(c,artifact):
    return subprocess.check_output(["java","-m","jdk.jdeps/com.sun.tools.javap.Main","-c","-p","-classpath",str(artifact),c],text=True)
def extract(s,name):
    matches=list(re.finditer(r"(?m)^  (?:public|protected|private|static)[^\n]*\([^\n]*;[ \t]*$",s))
    index=next(i for i,m in enumerate(matches) if name in m.group(0))
    return s[matches[index].end():matches[index+1].start() if index+1<len(matches) else None]
def ordered(s,*needles):
    offset=0
    for q in needles:
        at=s.find(q,offset)
        if at<0:raise AssertionError(q)
        offset=at+len(q)
def yes(msg,ts):
    ts()
    print("PASS U "+msg)
base="su.nightexpress.excellentcrates."
crate=dump(base+"crate.impl.Crate",excellent)
rarity=extract(crate," rollReward(org.bukkit.entity.Player, su.nightexpress.excellentcrates.crate.impl.Rarity)")
reward=extract(crate," rollReward(java.util.Collection")
yes("pinned Crate selects eligible rewards then one distinct rarity before second reward draw",
    lambda:ordered(rarity,"getRewards:","class java/util/HashMap","Stream.map:","Stream.forEach:","Rnd.getByWeight:","List.removeIf:","rollReward:(Ljava/util/Collection;"))
yes("pinned within-rarity roll builds separate reward weight map",lambda:ordered(reward,"class java/util/HashMap","Collection.forEach:","Rnd.getByWeight:"))
rn=dump("su.nightexpress.nightcore.util.random.Rnd",night)
yes("pinned NightCore ascending weight order sums and subtracts the bounded draw with inclusive break",
    lambda:ordered(extract(rn," getByWeight(java.util.List"),"List.sort:","DoubleStream.sum:","Method nextDouble:","dmul","dsub","ifgt","WeightedItem.getItem:"))
rw=dump(base+"crate.reward.AbstractReward",excellent)
yes("pinned reward eligibility tests rollable, permission requirements, cooldown and remaining capacity",
    lambda:ordered(extract(rw," canWin(org.bukkit.entity.Player)"),"isRollable:","fitRequirements:","isOnCooldown:","getAvailableRolls:"))
yes("pinned required permission semantics match any, not all",lambda:ordered(extract(rw," hasRequiredPermissions("),"Set.isEmpty:","Stream.anyMatch:"))
ud=dump(base+"data.crate.UserCrateData",excellent)
yes("pinned positive prior timestamp expires via TimeUtil before exact streak reset",
    lambda:ordered(extract(ud," queryStreak("),"Field cooldownTimestamp:","if le".replace(" ",""),"TimeUtil.isPassed:","resetCooldownAndStreak:"))
time=dump("su.nightexpress.nightcore.util.TimeUtil",night)
yes("pinned deadline does not expire at equality",lambda:ordered(extract(time," isPassed(long)"),"currentTimeMillis:","lcmp","ifle"))
opening=dump(base+"opening.AbstractOpening",excellent)
yes("pinned completion increments streak before elapsed-window read and chooses a new cooldown only when inactive",
    lambda:ordered(opening,"addOpeningStreak:","isOnCooldown:","hasCooldownBypassPermission:","getOpeningCooldownTime:","setCooldown:"))
manager=dump(base+"crate.CrateManager",excellent)
yes("pinned opening admission checks active fixed window before subtracting existing streak from limit",
    lambda:ordered(manager,"UserCrateData.isOnCooldown:","getOpeningLimitAmount:","queryOpeningStreak:","isub"))
limit=dump(base+"crate.limit.LimitValues",excellent)
yes("pinned DAILY branch constructs next local date at midnight then maps to epoch milliseconds",
    lambda:ordered(extract(limit," createCooldownTimestamp("),"TimeUtil.getCurrentDate:","LocalDate.plusDays:","LocalTime.MIDNIGHT:",
                   "LocalDateTime.of:","TimeUtil.toEpochMillis:"))
switch=dump(base+"crate.limit.LimitValues$1",excellent)
yes("pinned enum switch maps DAILY to the next-day branch rather than a fixed duration",
    lambda:ordered(switch,"CooldownMode.DAILY:", "CooldownMode.ordinal:", "iconst_2", "iastore"))
yes("pinned date calculation uses configured zone both for date and local-midnight conversion",
    lambda:(ordered(extract(time," getCurrentDate("),"getZoneId:","LocalDate.now:"),
            ordered(extract(time," toEpochMillis("),"getZoneId:","LocalDateTime.atZone:","ZonedDateTime.toInstant:","Instant.toEpochMilli:")))
reward_data=dump(base+"data.reward.RewardData",excellent)
yes("pinned positive per-reward deadline uses strict TimeUtil.isPassed and inversion for cooldown",
    lambda:(ordered(extract(reward_data," isOnCooldown("),"isCooldownExpired:","ifne"),
            ordered(extract(reward_data," isCooldownExpired("),"Field cooldownUntil:","ifle","TimeUtil.isPassed:")))
yes("pinned negative opening duration creates permanent -1 sentinel, not a past-dated opening",
    lambda:ordered(extract(time," createFutureTimestamp("),"dconst_0","ifge","long -1l","createTimestamp:"))
yes("pinned opening state recognizes negative as permanent and only expires positive deadlines",
    lambda:(ordered(extract(ud," isCooldownPermanent("),"Field cooldownTimestamp:","ifge"),
            ordered(extract(ud," queryStreak("),"Field cooldownTimestamp:","ifle","TimeUtil.isPassed:")))

# The item-price path is currency + an explicitly copied NightCore item definition, not a new crate cost type.
eco_type=dump(base+"crate.cost.type.impl.EcoCostType",excellent)
eco_entry=dump(base+"crate.cost.entry.impl.EcoCostEntry",excellent)
curr="su.nightexpress.nightcore.integration.currency."
manager_currency=dump(curr+"CurrencyManager",night)
item_currency=dump(curr+"impl.ItemStackCurrency",night)
yes("pinned crate currency loader reads currency identifier then double amount and constructs an economy cost",
    lambda:ordered(extract(eco_type," load("),"String vault","ConfigValue.read:","class java/lang/String","dconst_0","Double.doubleValue:","class su/nightexpress/excellentcrates/crate/cost/entry/impl/EcoCostEntry"))
yes("pinned fee checks resolved currency balance and withdraws through the same bridge",
    lambda:(ordered(extract(eco_entry," hasEnough("),"Field currencyId","Field amount","EconomyBridge.hasEnough:"),
            ordered(extract(eco_entry," take("),"Field currencyId","Field amount","EconomyBridge.withdraw:")))
yes("pinned currency manager reads the Items section via ItemStackCurrency not generic vault",
    lambda:(ordered(extract(manager_currency," loadItemCurrencies("),"String Items","FileConfig.getSection:"),
            ordered(extract(manager_currency," lambda$loadItemCurrencies$12("),"Field config","ItemStackCurrency.read:")))
yes("pinned item currency obtains its actual stack from the item tag; online enumeration and take use that stack",
    lambda:(ordered(extract(item_currency," read("),"ItemTag.read:","ItemTag.getItemStack:"),
            ordered(extract(item_currency," getBalance(org.bukkit.entity.Player)"),"Field itemStack","Players.countItem:"),
            ordered(extract(item_currency," take(org.bukkit.entity.Player"),"Field itemStack","d2i","Players.takeItem:")))
def formats(artifact,clazz,*needles):
    output=subprocess.check_output(["java","-m","jdk.jdeps/com.sun.tools.javap.Main","-v","-p","-classpath",str(artifact),clazz],text=True)
    for needle in needles:
        if needle not in output:raise AssertionError(needle)
yes("pinned serialized keys are Currency/Amount and Items.<id>.Tag.Value/DataVersion, from currencies.yml",
    lambda:(formats(excellent,base+"crate.cost.type.impl.EcoCostType",r"\u0001.Currency",r"\u0001.Amount"),
            formats(night,curr+"CurrencyManager","currencies.yml",r"Items.\u0001"),
            formats(night,curr+"impl.ItemStackCurrency",r"\u0001.Tag"),
            formats(night,"su.nightexpress.nightcore.util.ItemTag",r"\u0001.Value",r"\u0001.DataVersion")))

# Read-only preview semantics in the exact upstream binary, independent of the native fixture.
native_reward=dump(base+"crate.reward.impl.ItemReward",excellent)
yes("ItemReward preview chooses declared icon only for custom/empty and otherwise the first configured stack",
    lambda:ordered(extract(native_reward," getPreview()"),"Field customPreview:","ifne","List.isEmpty:","ifeq","AbstractReward.getPreview:","List.getFirst:"))
yes("ItemReward dispenses its configured item list, not the custom display icon",
    lambda:ordered(extract(native_reward," giveContent("),"getItems:","List.forEach:"))
limits=subprocess.check_output(["java","-m","jdk.jdeps/com.sun.tools.javap.Main","-p","-constants","-classpath",str(excellent),base+"util.CrateUtils"],text=True)
assert "int REWARD_ITEMS_LIMIT = 27;" in limits
print("PASS U pinned ExcellentCrates item-reward content bound is 27")

yes("ItemReward reader traverses section keys and appends resolved items without an index-based sort",
    lambda:(ordered(extract(native_reward," loadAdditional("),"FileConfig.getSection:","Set.forEach:"),
            ordered(extract(native_reward," lambda$loadAdditional$0("),"ItemHelper.read:","List.add:")))
section=dump("su.nightexpress.nightcore.config.FileConfig",night)
yes("NightCore section walks only immediate Bukkit keys",
    lambda:ordered(extract(section," getSection("),"getConfigurationSection:","iconst_0","ConfigurationSection.getKeys:"))
