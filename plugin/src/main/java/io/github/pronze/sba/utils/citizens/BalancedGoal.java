package io.github.pronze.sba.utils.citizens;

import io.github.pronze.sba.utils.citizens.FakeDeathTrait.AiGoal;

public class BalancedGoal implements FakeDeathTrait.AiGoal {

    BuildBedDefenseGoal bedDefenseGoal;
    AttackOtherGoal attackOtherGoal;

    /**
     * @param fakeDeathTrait
     */
    BalancedGoal(FakeDeathTrait fakeDeathTrait) {
        bedDefenseGoal = new BuildBedDefenseGoal(fakeDeathTrait);
        attackOtherGoal = new AttackOtherGoal(fakeDeathTrait);
    }

    boolean bed = false, atk = false;

    @Override
    public boolean isAvailable() {
        bed=atk=false;
        boolean isBedAvailable = bed = bedDefenseGoal.isAvailable();
        if (isBedAvailable)
            return true;
        if (bedDefenseGoal.isOver())
            return atk = attackOtherGoal.isAvailable();
            return false;
    }

    @Override
    public void doGoal() {
        if (bed)
            bedDefenseGoal.doGoal();
        if (atk)
            attackOtherGoal.doGoal();
    }
}