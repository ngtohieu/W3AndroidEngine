package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/** One spell, of the engine's own classes or of the behaviour files, with a caster in reach of all kinds of targets. */
final class BuiltInSpells extends BehaviorSpells {
	private final String id;

	private static final Map<String, String> DATA = new HashMap<>();
	static {
		for (final String line : new String[] { "ANsy 1,x001,1,1,300", "ANtm 1,1,9", "Acmg 0,0,0", "AUdp 0,0.5,1,0,0", "AUdr 0.5,0,1,0,0", "Adec x001,x001", "Adev 9,1", "Agl2 100", "ANdc undead,x001", "ANch 9", "AIco 9" }) {
			DATA.put(line.substring(0, 4), line.substring(5));
		}
	}

	BuiltInSpells(final String id) {
		super(id, PARTNERS.getOrDefault(id, "Amim"), "Amim", "Aply");
		this.id = id;
	}

	/** Every ability code the engine has a class of its own for. */
	static List<String> codes() throws IOException {
		final ContinuedGame game = new ContinuedGame(new BehaviorSpells("Amim", "Aply"));
		final Map<?, ?> types = (Map<?, ?>) TestObjects.get(game.game.getAbilityData(),
				"codeToAbilityTypeDefinition");
		final List<String> codes = new ArrayList<>();
		for (final Object code : types.keySet()) {
			if (!KINDS.containsKey(code.toString())) {
				codes.add(code.toString());
			}
		}
		game.close();
		codes.sort(null);
		return codes;
	}

	/** An undead that counts as summoned. */
	static final String UNDEAD = "v0u1";
	static final String HALL = "v0t1";
	/** Has no cast point and no backswing. */
	static final String QUICK = "v0q1";
	static final String CASTER = "v001";

	@Override
	String units() {
		// What a unit devours goes into its cargo.
		final String list = "abilList=" + this.id + (this.id.matches("Adev|ACdv") ? ",Advc" : "");
		return super.units() + type(UNDEAD, "type=undead,summoned", "race=undead") + type(HALL, "isbldg=1",
				"type=townhall") + type(QUICK, "castpt=0", "castbsw=0", list) + type(CASTER, list);
	}

	@Override
	String destructables() {
		return super.destructables() + "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n";
	}

	@Override
	String abilities() {
		final StringBuilder text = new StringBuilder("\n[" + this.id + "]\ncode=" + this.id + "\nlevels=1\n");
		final String[] data = DATA.getOrDefault(this.id, "1,1,1,1,1,1,1,1,1").split(",");
		for (int i = 0; i < data.length; i++) {
			text.append("Data").append((char) ('A' + i)).append("1=").append(data[i]).append('\n');
		}
		if (KINDS.containsKey(this.id)) {
			return super.abilities();
		}
		return super.abilities() + "[Advc]\ncode=Advc\nlevels=1\nDataA1=1\n" + text + "Rng1=600\nDur1=2\nHeroDur1=2\nArea1=300\nCost1=10\nCool1=3\nCast1=0\n"
				+ "BuffID1=B" + this.id.substring(1) + ",C" + this.id.substring(1) + ",D" + this.id.substring(1) + "\nEfctID1=X"
				+ this.id.substring(1) + "\nUnitID1=x001\nMissilespeed=900\nMissileHoming=1\n"
				+ "targs1=ground,air,structure,ward,enemy,friend,self,neutral,organic,mechanical,hero,nonhero,alive,dead,vuln,invu,tree,player\n";
	}

	/** Orders the ability at the first of the targets it takes, with a reason if there is none. */
	static String order(final ContinuedGame game, final CUnit caster, final CAbility ability, final int order, final CWidget... targets) {
		final int player = caster.getPlayerIndex();
		final BooleanAbilityActivationReceiver use = BooleanAbilityActivationReceiver.INSTANCE;
		ability.checkCanUse(game.game, caster, player, order, false, use);
		if (!use.isOk()) {
			return "cannot be used";
		}
		final String name = ability.getAlias().toString();
		final BooleanAbilityTargetCheckReceiver<CWidget> atUnit = BooleanAbilityTargetCheckReceiver.getInstance();
		for (final CWidget target : targets) {
			ability.checkCanTarget(game.game, caster, player, order, false, target, atUnit.reset());
			if (atUnit.isTargetable()) {
				game.order(caster, name, order, target.getHandleId(), false);
				return null;
			}
		}
		final BooleanAbilityTargetCheckReceiver<AbilityPointTarget> atPoint = BooleanAbilityTargetCheckReceiver.getInstance();
		ability.checkCanTarget(game.game, caster, player, order, false, new AbilityPointTarget(1250, 1050), atPoint.reset());
		if (atPoint.isTargetable()) {
			game.order(caster, name, order, 1250, 1050, false);
			return null;
		}
		final BooleanAbilityTargetCheckReceiver<Void> alone = BooleanAbilityTargetCheckReceiver.getInstance();
		ability.checkCanTargetNoTarget(game.game, caster, player, order, false, alone.reset());
		if (alone.isTargetable()) {
			game.order(caster, name, order, false);
			return null;
		}
		return "takes no target";
	}

}
