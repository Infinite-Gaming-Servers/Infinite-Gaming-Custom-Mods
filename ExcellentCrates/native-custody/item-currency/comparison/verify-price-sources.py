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
