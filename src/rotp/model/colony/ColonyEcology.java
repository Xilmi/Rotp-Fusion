/*
 * Copyright 2015-2020 Ray Fowler
 * 
 * Licensed under the GNU General Public License, Version 3 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * 
 *     https://www.gnu.org/licenses/gpl-3.0.html
 * 
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package rotp.model.colony;

import java.awt.event.MouseEvent;

import javax.swing.SwingUtilities;

import rotp.model.empires.Empire;
import rotp.model.planet.Planet;
import rotp.model.tech.TechAtmosphereEnrichment;
import rotp.model.tech.TechTree;

public final class ColonyEcology extends ColonySpendingCategory {
    private static final long serialVersionUID = 1L;
    private static final int SOIL_UPGRADE_BC = 150;
    private float hostileBC = 0;
    private float soilEnrichBC = 0;
    private float wasteCleaned = 0;
    private float unallocatedBC = 0;

    private float newGrownPopulation = 0;
    private float newPurchasedPopulation = 0;
    private float newBiosphereIncrease = 0;

    private boolean atmosphereCompleted = false;
    private boolean soilEnrichCompleted = false;
    private boolean terraformCompleted = false;
    private boolean populationGrowthCompleted = false;
    private int expectedPopGrowth = 0;
    private float floatPopGrowth = 0;

	// Ecology stages that compete for the BC left after waste cleanup.
	// Waste cleanup always comes first and is not part of this ordering.
	private static final int STAGE_HABITABILITY	= 0; // atmosphere + soil enrichment (Fertile/Gaia)
	private static final int STAGE_TERRAFORM	= 1; // size terraforming
	private static final int STAGE_POPULATION	= 2; // population purchase

	ColonyEcology (Colony c)	{ super(c); }

	// Order in which the stages are funded, chosen by the governor option "Eco Spending Order".
	// The default ("Habitability") is the historical order.
	// This is a governor (player-side) option: AI empires always use the default order.
	private int[] spendingOrder()	{
		String order = empire().isHumanEmpire() ? govOptions().ecoSpendingOrder() : "Habitability";
		switch (order) {
			case "Terraform":
				return new int[] { STAGE_TERRAFORM, STAGE_HABITABILITY, STAGE_POPULATION };
			case "PopulationThenTerraform":
				return new int[] { STAGE_POPULATION, STAGE_TERRAFORM, STAGE_HABITABILITY };
			case "PopulationThenHabitability":
				return new int[] { STAGE_POPULATION, STAGE_HABITABILITY, STAGE_TERRAFORM };
			case "Habitability":
			default:
				return new int[] { STAGE_HABITABILITY, STAGE_TERRAFORM, STAGE_POPULATION };
		}
	}
	// Running state of upcomingResult(): remaining BC, advice text, and the status to show
	// if a stage could not be fully funded (null while all stages so far were affordable).
	private static final class Preview {
		float bc;
		String advice;
		String status;
		Preview(float bc, String advice)	{ this.bc = bc; this.advice = advice; }
	}

    public boolean atmosphereCompletedThisTurn()        { return atmosphereCompleted; }
    public boolean soilEnrichCompletedThisTurn()        { return soilEnrichCompleted; }
    public boolean terraformCompletedThisTurn()         { return terraformCompleted; }
    public boolean populationGrowthCompletedThisTurn()  { return populationGrowthCompleted && populationGrowthCompleted(); }
	boolean populationGrowthCompleted()					{ return colony.population() >= colony.maxSize(); }
    public boolean terraformCompleted()                 { return planet().currentSize() >= colony.maxSize(); }

    public boolean isTerraformed() {
    	switch (options().selectedAutoTerraformEnding()) {
    	case "Cleaned":
    		return empire().ignoresPlanetEnvironment() || waste() == 0;
    	case "Terraformed":
    		return planet().currentSize() >= planet().maxSize()
        		&& (empire().ignoresPlanetEnvironment() || waste() == 0);
    	case "Populated":
    	default:
    		return colony.population() >= planet().maxSize()
            		&& (empire().ignoresPlanetEnvironment() || waste() == 0);
    	}
    }
    void checkPlanetImprovement(GovWorksheet gws)	{
    	planet().potentialImprovement(tech(), gws);
    	if (gws.canTerraformAtmosphere)
            gws.atmosphereCost = max(0, atmosphereTerraformCost() - hostileBC);

    	if (gws.canEnrichSoil) {
    		//gws.enrichSoilCost = enrichSoilCost() - soilEnrichBC;
    		gws.nextEnrichSoilCost = SOIL_UPGRADE_BC - soilEnrichBC;
    	}

    	if (gws.canTerraform)
    		gws.terraformCost = tech().popIncreaseCost() * gws.terraformIncrease;
    }
    @Override
    public int categoryType()    { return Colony.ECOLOGY; }
    @Override
    public boolean isCompleted() {
		return colony.population() >= planet().maxSize()
        		&& (empire().ignoresPlanetEnvironment() || waste() == 0);
    }
	public float completedPct()	{ return colony.population() / planet().maxSize(); }
	@Override public boolean isCompleted(int maxMissingPop) {
    	boolean noWaste = empire().ignoresPlanetEnvironment() || waste() == 0;
    	if (noWaste) {
    		float missingPop = planet().maxSize() - colony.population() + colony.inTransport();
    		return missingPop <= maxMissingPop;
    	}
    	return false;
    }
    @Override
    public float orderedValue() {
        return max(super.orderedValue(),
                    colony.orderAmount(Colony.Orders.SOIL),
                    colony.orderAmount(Colony.Orders.ATMOSPHERE),
                    colony.orderAmount(Colony.Orders.TERRAFORM));
    }
    @Override
    public void removeSpendingOrders()   {
        colony.removeColonyOrder(Colony.Orders.SOIL);
        colony.removeColonyOrder(Colony.Orders.ATMOSPHERE);
        colony.removeColonyOrder(Colony.Orders.TERRAFORM);
    }
	void capturedBy(Empire newCiv)	{
        if (newCiv == empire())
            return;
        hostileBC = 0;
        soilEnrichBC = 0;
        unallocatedBC = 0;
        wasteCleaned = 0;
        newGrownPopulation = 0;
        newPurchasedPopulation = 0;
        newBiosphereIncrease = 0;
        atmosphereCompleted = false;
        soilEnrichCompleted = false;
        terraformCompleted = false;
        populationGrowthCompleted = false;
        expectedPopGrowth = 0;
    }
    public float waste()           { return planet().waste(); }
	void addWaste(float w)			{ planet().addWaste(w); }
	private float atmosphereTerraformCost()	{ return TechAtmosphereEnrichment.hostileTech.cost; }
	private float enrichSoilCost()	{
        if (!tech().enrichSoil())
            return 0;

        int envDiff = tech().topSoilEnrichmentTech().environment - planet().environment();
        return Math.max(0, envDiff * SOIL_UPGRADE_BC);
    }
    public float terraformCost() {
        float roomToGrow = Math.max(0, colony.maxSize() - planet().currentSize());
        if (roomToGrow <= 0)
            return 0;

        return roomToGrow * tech().popIncreaseCost();
    }
	private float wasteWillClean(float availableBC, float wasteToClean)	{
        Empire emp = empire();
        if (emp.ignoresPlanetEnvironment())
            return 0;
        else
            return max(0, min((availableBC * emp.tech().wasteElimination()), wasteToClean));
    }
	private float wasteWillClean(float availableBC)	{  return wasteWillClean(availableBC, waste()); }
    @Override
    public void nextTurn(float totalProd, float totalReserve) {
        final Colony c = colony();
        final Planet p = planet();
        final Empire emp = empire();
        TechTree tr = emp.tech();
        newGrownPopulation = c.normalPopGrowth();
        wasteCleaned = 0;

        float prodBC = pct()* totalProd;
        float rsvBC = pct() * totalReserve;
        float newBC = totalAvailableBCthisCategory(totalProd, totalReserve);

        // add new waste created from this turn & clean it up
        addWaste(c.newWaste());
        wasteCleaned = wasteWillClean(newBC);
        newBC -= (wasteCleaned / tr.wasteElimination());

        // spend the remaining BC on habitability, terraforming and population,
        // in the order chosen by the governor option "Eco Spending Order"
        for (int stage : spendingOrder()) {
            switch (stage) {
                case STAGE_HABITABILITY:	newBC = spendOnHabitability(newBC, p, emp, tr);	break;
                case STAGE_TERRAFORM:		newBC = spendOnTerraform(newBC, c, p, tr);		break;
                default:					newBC = spendOnPopulation(newBC, c, p, tr);		break;
            }
        }

        // for poor planets, we want to assume that as much
        // of the remaining BC left (ecoProd) is from reserve
        // this minimizes loss when sending back to the reserve
        float planetAdj = p.productionAdj();
        if (planetAdj < 1) {
            float unadjustedBC = min(rsvBC, newBC);
            float adjustedBC = (newBC - unadjustedBC) * planetAdj;
            unallocatedBC += (unadjustedBC + adjustedBC);
        }
        // for normal/rich planets, we want to assume that as much
        // of the remaining BC left (ecoProd) is from planetary
        // production.. to maximum BC send to the reserve
        else {
            float unadjustedBC = max(0, newBC-prodBC);
            float adjustedBC = (newBC - unadjustedBC) * planetAdj;
            unallocatedBC += (unadjustedBC + adjustedBC);
        }
		if (unallocatedBC < 0)
			unallocatedBC = 0;
    }
	// try to convert hostile atmosphere, then enrich soil
	private float spendOnHabitability(float newBC, Planet p, Empire emp, TechTree tr)	{
        // try to convert hostile atmosphere
        atmosphereCompleted = false;
        if (p.canTerraformAtmosphere(emp))  { 
            float hostileCost = min((atmosphereTerraformCost() - hostileBC), newBC);
            hostileCost = max(hostileCost,0);
            hostileBC += hostileCost;
            newBC -= hostileCost;
            atmosphereCompleted = hostileBC >= atmosphereTerraformCost();
            if (atmosphereCompleted) {
                hostileBC = 0;
                p.terraformAtmosphere();
            }
        }

        //if not Hostile & civ has SoilEnrichment that will improvement this environment,
        // then try to pay for soil enrichment...
        soilEnrichCompleted = false;
        if (!p.isEnvironmentHostile() && tr.enrichSoil() && (tr.topSoilEnrichmentTech().environment > p.environment()))  {
            float enrichCost = min(newBC,enrichSoilCost() - soilEnrichBC);
            enrichCost = max(enrichCost,0);
            soilEnrichBC += enrichCost;
            newBC -= enrichCost;
            while (soilEnrichBC >= SOIL_UPGRADE_BC) {
                soilEnrichBC -= SOIL_UPGRADE_BC;
                p.enrichSoil();
            }
            soilEnrichCompleted = p.environment() >= tr.topSoilEnrichmentTech().environment;
        }
        return newBC;
	}
	private float spendOnTerraform(float newBC, Colony c, Planet p, TechTree tr)	{
        // try to terraform planet to maxSize
        float terraformCost = terraformCost();
        newBiosphereIncrease = 0;

        terraformCompleted = false;
        if ((newBC > 0) && (terraformCost > 0)) {
            terraformCost = min(newBC, terraformCost);
            newBiosphereIncrease = terraformCost / tr.topTerraformingTech().costPerMillion;
            newBC -= terraformCost;
            p.terraformBiosphere(newBiosphereIncrease);
            terraformCompleted = (newBiosphereIncrease > 0) && (p.currentSize() >= c.maxSize());
        }
        return newBC;
	}
	private float spendOnPopulation(float newBC, Colony c, Planet p, TechTree tr)	{
        // try to buy new population
        populationGrowthCompleted = false;
        newPurchasedPopulation = 0;
        if (newBC > 0) {
            newPurchasedPopulation = newBC / colony().popPurchaseCost();
            newPurchasedPopulation = min(newPurchasedPopulation,(p.currentSize() - c.population() + c.inTransport() - newGrownPopulation
                    - c.popLandingAfterProductionThisTurn())); // "Work then travel": keep room for landing transports
            newPurchasedPopulation = max(newPurchasedPopulation,0);
            newBC -= (newPurchasedPopulation* colony().popPurchaseCost());
        }
        return newBC;
	}
    @Override
    public void assessTurn() {
        final Colony c = colony();
        float orderAmt = 0;
        if (atmosphereCompletedThisTurn()) {
            orderAmt = max(orderAmt, c.orderAmount(Colony.Orders.ATMOSPHERE));
            c.removeColonyOrder(Colony.Orders.ATMOSPHERE);
        }
        if (soilEnrichCompletedThisTurn()) {
            orderAmt = max(orderAmt, c.orderAmount(Colony.Orders.SOIL));
            c.removeColonyOrder(Colony.Orders.SOIL);
        }
        if (terraformCompletedThisTurn()) {
            orderAmt = max(orderAmt, c.orderAmount(Colony.Orders.TERRAFORM));
            c.removeColonyOrder(Colony.Orders.TERRAFORM);
        }
        if (populationGrowthCompletedThisTurn()) {
            orderAmt = max(orderAmt, c.orderAmount(Colony.Orders.POPULATION));
            c.removeColonyOrder(Colony.Orders.POPULATION);
        }

        c.addFollowUpSpendingOrder(orderAmt);
    }
	void commitTurn()	{
        final Colony c = colony();
        addWaste(-wasteCleaned);
        c.setPopulation(c.population() + newGrownPopulation + newPurchasedPopulation);
        populationGrowthCompleted = ((newGrownPopulation+newPurchasedPopulation) > 0) && (c.population() >= c.maxSize());

        // if affected by waste, deduct population due to decreased planet size
        if (!empire().ignoresPlanetEnvironment()) {
            float pop = colony().population();
            float size = planet().sizeAfterWaste();
            if (pop > size) {
                float over = pop - size;
                float loss= over/pop * .1f * over;
                loss=min(loss,over);
                c.setPopulation(c.population()-loss);
            }
        }
        if (c.population() < 0)
        {
            err("ERROR: bad pop for ", c.name(), " pop:"+c.population(), " newGrown:", str(newGrownPopulation), " newPurchased:", str(newPurchasedPopulation));
        }

        if (!empire().divertColonyExcessToResearch())
            empire().addReserve(unallocatedBC);
        unallocatedBC = 0;
    }
	int upcomingPopGrowth()	{
        upcomingResult();
        return expectedPopGrowth;
    }
    public float upcomingPopGrowthFloat() {
        upcomingResult();
        return floatPopGrowth;
    }
    @Override
    public boolean warning() {
        if (empire().ignoresPlanetEnvironment())
            return false;

        float newBC = totalAvailableBCthisCategory(colony.totalProductionIncome(), colony.maxReserveIncome());
        newBC = max(0, newBC);
        return (newBC < colony.wasteCleanupCost());
    }
	@Override float incomeAdjust()	{ return 1f; }
	@Override public String[] upcomingResult()	{
		final Planet p = planet();
		UpcomingResult uR = new UpcomingResult();
		float newBC = uR.nextBC;
		float cost;
		String adviceStr = uR.adviceHeader();

		// new population
		float afterOutTrans = uR.currentPop - uR.sentPop;
		if (uR.sentPop > 0)
			adviceStr += NEWLINE + text("MAIN_COLONY_SENT_POP_HELP", fmt(uR.sentPop, 1), fmt(afterOutTrans, 1));

		// Currently, this assumes that all incoming transports will not be shot down.
		if (uR.nextTurnTr > 0)
			adviceStr += NEWLINE + text("MAIN_COLONY_INCOMING_POP_HELP", fmt(uR.nextTurnTr, 0), fmt(uR.workingPop, 1));
		final float futureTr = uR.longTermTr - uR.nextTurnTr;
		if (futureTr > 0)
			adviceStr += NEWLINE + text("MAIN_COLONY_FUTURE_TRANSP_HELP", fmt(futureTr, 0));

		float expGrowth  = p.normalPopGrowth(uR.workingPop);
		float expPop = min(uR.workingPop+expGrowth, uR.currentSize);
		floatPopGrowth = expPop - uR.currentPop;  // BR: To allow fine tuning
		expectedPopGrowth = (int) (expPop) - (int) uR.currentPop; // BR: ?!
		final float afterGrowth = uR.workingPop + expGrowth;
		adviceStr += NEWLINE + text("MAIN_COLONY_NORMAL_GROW_HELP", fmt(expGrowth, 1), fmt(afterGrowth, 1));

		// check for waste cleanup
		cost = colony.wasteCleanupCost(uR.workingPop);
		if (newBC < cost) {
			adviceStr += NEWLINE + text("MAIN_COLONY_WASTE_BC_HELP", fmt(newBC, 1), fmt(cost, 1));
			int tick = ceil(cost/uR.nextTotalBC * MAX_TICKS) - allocation();
			adviceStr += NEWLINE + text("MAIN_COLONY_WASTE_TICK_HELP", tick);
			return new String[] {text(wasteText), adviceStr};
		}

		if (uR.nextBC == 0)
			return new String[] {text(noneText), adviceStr};
		if (newBC == cost)
			return new String[] {text(cleanupText), adviceStr};

		newBC -= cost;
		// check habitability, terraforming and population purchase,
		// in the order chosen by the governor option "Eco Spending Order"
		final Empire emp = colony.empire();
		final TechTree tr = emp.tech();
		Preview pv = new Preview(newBC, adviceStr);
		for (int stage : spendingOrder()) {
			switch (stage) {
				case STAGE_HABITABILITY:	previewHabitability(pv, p, emp, tr);			break;
				case STAGE_TERRAFORM:		previewTerraform(pv, uR, tr);					break;
				default:					previewPopulation(pv, uR, tr, afterGrowth);	break;
			}
			if (pv.status != null)
				return new String[] {pv.status, pv.advice};
		}
		newBC = pv.bc;
		adviceStr = pv.advice;
		if (allocation() == cleanupAllocationNeeded())
			return new String[] {text(cleanupText), adviceStr};

		// if less <1% of income, show "Clean", else show "Reserve"
		if (newBC <= (colony.totalIncome()/100))
			return new String[] {text(growthText), adviceStr};
		adviceStr += uR.adviceSurplus(newBC);
		return new String[] {overflowText(), adviceStr};
	}
	// upcomingResult() stage: atmospheric terraforming, then soil enrichment
	private void previewHabitability(Preview pv, Planet p, Empire emp, TechTree tr)	{
		float cost;
		final boolean canTerraformAtmosphere = p.canTerraformAtmosphere(emp);
		if (canTerraformAtmosphere) {
			cost = atmosphereTerraformCost() - hostileBC;
			if (pv.bc < cost) {
				pv.advice += NEWLINE + text("MAIN_COLONY_ATM_TERRA_HELP", fmt(pv.bc, 1), fmt(cost, 1));
				pv.status = text(atmosphereText);
				return;
			}
			pv.advice += NEWLINE + text("MAIN_COLONY_ATM_TERRA_HELP", fmt(cost, 1), fmt(cost, 1));
			pv.bc -= cost;
		}

		// check for soil enrichment
		if ((!p.isEnvironmentHostile()) || canTerraformAtmosphere) {
			if (tr.enrichSoil()) {
				float accumBC = soilEnrichBC;
				for (int env=p.environment(); env<tr.topSoilEnrichmentTech().environment; env++) {
					String key = p.isEnvironmentFertile() ? "MAIN_COLONY_ENRICH_GAIA_HELP" : "MAIN_COLONY_ENRICH_FERTILE_HELP";
					cost = SOIL_UPGRADE_BC - accumBC;
					if (pv.bc < cost) {
						pv.advice += NEWLINE + text(key, fmt(pv.bc + accumBC, 1), fmt(SOIL_UPGRADE_BC, 1));
						pv.status = text(enrichSoilText);
						return;
					}
					pv.advice += NEWLINE + text(key, fmt(SOIL_UPGRADE_BC, 1), fmt(SOIL_UPGRADE_BC, 1));
					if (accumBC > SOIL_UPGRADE_BC) // should not!
						accumBC -= SOIL_UPGRADE_BC;
					else {
						accumBC = 0;
						pv.bc -= cost;
					}
				}
			}
		}
	}
	// upcomingResult() stage: size terraforming
	private void previewTerraform(Preview pv, UpcomingResult uR, TechTree tr)	{
		final float maxPopSize  = colony.maxSize();
		final float roomToGrow  = maxPopSize - uR.currentSize;
		if (roomToGrow > 0) {
			final float costPerMillion = tr.topTerraformingTech().costPerMillion;
			float cost = roomToGrow * costPerMillion;
			if (pv.bc < cost) {
				final float newSpace = pv.bc/costPerMillion;
				pv.advice += NEWLINE + text("MAIN_COLONY_TERRAFORM_HELP", fmt(newSpace, 1), fmt(uR.currentSize+newSpace, 1));
				pv.status = text(terraformText);
				return;
			}
			pv.advice += NEWLINE + text("MAIN_COLONY_TERRAFORM_HELP", fmt(roomToGrow, 1), fmt(maxPopSize, 1));
			pv.bc -= cost;
		}
	}
	// upcomingResult() stage: purchasing new pop; also refines the expected pop growth
	private void previewPopulation(Preview pv, UpcomingResult uR, TechTree tr, float afterGrowth)	{
		final float maxPopSize = colony.maxSize();
		final float newPopPurchaseable = getNewPopPurchasableShortTerm();
		if (newPopPurchaseable > 0) {
			final float newPopCost = colony().popPurchaseCost();
			float cost = newPopPurchaseable * newPopCost;
			final float cloned = min(newPopPurchaseable, pv.bc/newPopCost);
			final float pop = afterGrowth + cloned;
			floatPopGrowth = pop - uR.currentPop;
			expectedPopGrowth = (int) pop - (int) uR.currentPop;
			if (pv.bc < cost) {
				pv.advice += NEWLINE + text("MAIN_COLONY_CLONING_HELP", fmt(cloned), fmt(pop, 1));
				pv.status = text(growthText);
				return;
			}
			pv.advice += NEWLINE + text("MAIN_COLONY_CLONING_HELP", fmt(newPopPurchaseable, 1), fmt(maxPopSize, 1));
			pv.bc -= cost;
		}
		else {
			floatPopGrowth = maxPopSize - uR.currentPop;
			expectedPopGrowth = (int) maxPopSize - (int) uR.currentPop;
		}
	}
    @Override public float[] excessSpending() {
        final Colony c = colony();
        if (c.allocation(categoryType()) == 0)
            return new float[] {0, 0};

        float totalBC = totalAvailableBCthisCategory(c.totalProductionIncome(), c.maxReserveIncome());
        
        // deduct cost to clean industrial waste
        float cleanCost = c.wasteCleanupCost();
        if (totalBC <= cleanCost)
            return new float[] {0, 0};

        totalBC -= cleanCost;

        Planet p = planet();
        Empire emp = empire();
        TechTree tr = emp.tech();
        // deduct the cost of each stage, in the order chosen by the governor option "Eco Spending Order"
        for (int stage : spendingOrder()) {
            switch (stage) {
                case STAGE_HABITABILITY:	totalBC = deductHabitabilityCost(totalBC, p, emp, tr);	break;
                case STAGE_TERRAFORM:		totalBC = deductTerraformCost(totalBC, c, p, tr);		break;
                default:					totalBC = deductPopulationCost(totalBC, tr);				break;
            }
            if (Float.isNaN(totalBC)) // stage not affordable: no excess
                return new float[] {0, 0};
        }

        float reserveBC  = max(0,totalBC);
        return new float[] {reserveBC, reserveBC};
    }
	// excessSpending() stages: return the remaining BC, or NaN if the stage can't be fully funded
	private float deductHabitabilityCost(float totalBC, Planet p, Empire emp, TechTree tr)	{
        boolean canTerraformAtmosphere = p.canTerraformAtmosphere(emp);
        // deduct cost for atmospheric terraforming
        if (canTerraformAtmosphere) {
            float atmoCost = atmosphereTerraformCost() - hostileBC;
            if (totalBC <= atmoCost)
                return Float.NaN;
            totalBC -= atmoCost;
        }

        // deduct cost for soil enrichment
        if (!emp.ignoresPlanetEnvironment()) {
            if ((! p.isEnvironmentHostile()) || canTerraformAtmosphere) {
                if (tr.enrichSoil()) {
                    int envUpgrade = tr.topSoilEnrichmentTech().environment - p.environment();
                    if (envUpgrade > 0) {
                        float enrichCost = (envUpgrade * SOIL_UPGRADE_BC) - soilEnrichBC;
                        if (totalBC < enrichCost)
                            return Float.NaN;
                        totalBC -= enrichCost;
                    }
                }
            }
        }
        return totalBC;
	}
	private float deductTerraformCost(float totalBC, Colony c, Planet p, TechTree tr)	{
        float maxPopSize = c.maxSize();
        float roomToGrow = maxPopSize - p.currentSize();
        if (roomToGrow > 0) {
            float tformCost = roomToGrow * tr.topTerraformingTech().costPerMillion;
            if (totalBC < tformCost)
                return Float.NaN;
            totalBC -= tformCost;
        }
        return totalBC;
	}
	private float deductPopulationCost(float totalBC, TechTree tr)	{
        float newPopPurchaseable = getNewPopPurchasableShortTerm();
        if (newPopPurchaseable > 0) {
            float growthCost = newPopPurchaseable * colony().popPurchaseCost();
            if (totalBC < growthCost)
                return Float.NaN;
            totalBC -= growthCost;
        }
        return totalBC;
	}

    // get how many pops purchasable
    private float getNewPopPurchasableShortTerm() {
        float maxPopSize = colony.maxSize();
        float newPopPurchaseable = maxPopSize - colony.workingPopulation() - colony.normalPopGrowth();
        switch (options().selectedPopGrowthFactor()) {
            case "Reduced":
                newPopPurchaseable = min(newPopPurchaseable, maxPopSize/colony().popPurchaseCost());
        }
        if (newPopPurchaseable < 0) {
            return 0;
        }
        return newPopPurchaseable;
    }
    private float getNewPopPurchasableLongTerm(float targetPopRatio) {
        float maxPopSize = targetPopRatio * colony.maxSize();
        float newPopPurchaseable = maxPopSize - colony.expectedPopulationLongTerm();
        switch (options().selectedPopGrowthFactor()) {
            case "Reduced":
                newPopPurchaseable = min(newPopPurchaseable, maxPopSize/colony().popPurchaseCost());
        }
        if (newPopPurchaseable < 0)
            return 0;
        return newPopPurchaseable;
    }
    private float targetSpendingNeeded(float targetPopPct) {
        // cost to terraform planet
        float tform = terraformSpendingNeeded();
        // try to buy new population
        float newPopCost = getNewPopPurchasableLongTerm(targetPopPct) * colony().popPurchaseCost();
        newPopCost = max(0,newPopCost);
        return tform + newPopCost;
    }
    public float maxSpendingNeeded() { return targetSpendingNeeded(1.0f); }
	float[] planetBoostCost()	{
    	float[] planetBoostCost = new float[5];
        Empire emp = empire();
        TechTree tech = emp.tech();
        Planet planet = planet();
        float soilEnrichBCCopy = soilEnrichBC;
        if (planet.isEnvironmentHostile()) {
            if (planet.canTerraformAtmosphere(emp)) {
            	planetBoostCost[0] = max(0, atmosphereTerraformCost() - hostileBC);

            	if (tech.enrichSoil()) {
            		int deltaEnv = tech.topSoilEnrichmentTech().environment - planet.environment();
            		if (deltaEnv > 1) {
            			planetBoostCost[1] = max(0, SOIL_UPGRADE_BC - soilEnrichBCCopy);
            			soilEnrichBCCopy -= SOIL_UPGRADE_BC;
            			if (deltaEnv > 2)
            				planetBoostCost[2] = max(0, SOIL_UPGRADE_BC - soilEnrichBCCopy);
            		}
            	}
            }
        }
        else if (planet.isEnvironmentNormal()) {
        	if (tech.enrichSoil()) {
        		int deltaEnv = tech.topSoilEnrichmentTech().environment - planet.environment();
        		if (deltaEnv > 0) {
        			planetBoostCost[1] = max(0, SOIL_UPGRADE_BC - soilEnrichBCCopy);
        			soilEnrichBCCopy -= SOIL_UPGRADE_BC;
        			if (deltaEnv > 1)
        				planetBoostCost[2] = max(0, SOIL_UPGRADE_BC - soilEnrichBCCopy);
        		}
        	}
        }
        else if (planet.isEnvironmentFertile()) {
        	if (tech.enrichSoil()) {
        		int deltaEnv = tech.topSoilEnrichmentTech().environment - planet.environment();
        		if (deltaEnv > 0)
        			planetBoostCost[2] = max(0, SOIL_UPGRADE_BC - soilEnrichBCCopy);
        	}
        }

        float roomToGrow = colony.maxSize() - planet.currentSize();
        if (roomToGrow > 0)
        	planetBoostCost[3] = max(0, roomToGrow * tech.popIncreaseCost());

        for (int i=0; i<4; i++)
        	planetBoostCost[4] += planetBoostCost[i];

        return planetBoostCost;
    }
	private float terraformSpendingNeeded()	{
        float cleanCost = colony.minimumCleanupCost();
        Empire emp = empire();
        TechTree tech = emp.tech();
        Planet planet = planet();
        // try to convert hostile atmosphere
        float hostileCost = 0;

        if (planet.canTerraformAtmosphere(emp))
            hostileCost = max(0, atmosphereTerraformCost() - hostileBC);

        // don't count enrichSoil cost unless not hostile or civ can terraform hostile
        float enrichCost = 0;
        // if (!emp.ignoresPlanetEnvironment()) { // BR: Still useful for size improvement
            if (!planet.isEnvironmentHostile() || planet.canTerraformAtmosphere(emp)) {
                if (tech.enrichSoil() && (tech.topSoilEnrichmentTech().environment > planet.environment())) {
                    enrichCost = ((tech.topSoilEnrichmentTech().environment - planet.environment()) * SOIL_UPGRADE_BC) - soilEnrichBC;
                    enrichCost = max(0,enrichCost);
                }
            }
        // }
        // try to terraform planet to maxSize (currently not counting incr from previous terraforms)
        float roomToGrow = colony.maxSize() - planet.currentSize();
        float terraformCost = 0;

        if (roomToGrow > 0) {
            terraformCost = roomToGrow * tech.popIncreaseCost();
            terraformCost = max(0,terraformCost);
        }
        return cleanCost + hostileCost + enrichCost + terraformCost;
    }
	public int terraformAllocationNeeded()	{ return terraformAllocationNeeded(colony.totalProductionIncome() + colony.maxReserveIncome()); }
	public int terraformAllocationNeeded(float prod)	{
        float needed = terraformSpendingNeeded();
        if (needed == 0)
            return 0;
        float pctNeeded = min(1, needed / prod);
        int ticks = (int) Math.ceil(pctNeeded * MAX_TICKS);
        return ticks;
    }
    public int cleanupAllocationNeeded() {
        float needed = colony.minimumCleanupCost();
        if (needed == 0)
            return 0;
        float prod = colony.totalIncome();
        float pctNeeded = min(1, needed / prod);
        int ticks = (int) Math.ceil(pctNeeded * MAX_TICKS);
        return ticks;
    }
	int maxAllocationNeeded(GovWorksheet gws)	{ return targetAllocationNeeded(gws.targetPopPercent, gws.totalIncome); }
    public int maxAllocationNeeded()	{ return targetAllocationNeeded(1.0f, colony.totalIncome()); }
    private int targetAllocationNeeded(float targetPopPct, float totalIncome)	{
        float needed = targetSpendingNeeded(targetPopPct);
        if (needed <= 0)
            return 0;
        float pctNeeded = min(1, needed / totalIncome);
        int ticks = (int) Math.ceil(pctNeeded * MAX_TICKS);
		int cleaned = cleanupAllocationNeeded();
		return max(cleaned, ticks);
    }
	@Override public int refreshAllocationNeeded(boolean prioritized, boolean hadShipSpending, float targetPopPct, float income) {
		return targetAllocationNeeded(targetPopPct, income);
	}
	@Override public int smoothAllocationNeeded(boolean prioritized, float income)	{ return targetAllocationNeeded(1.0f, income); }
	@Override public int smartAllocationNeeded(MouseEvent e, float income)	{
		int cleaned = cleanupAllocationNeeded();
		if (e==null || SwingUtilities.isLeftMouseButton(e))
			return max(cleaned, targetAllocationNeeded(1.0f, income));
		if (SwingUtilities.isRightMouseButton(e))
			return max(cleaned, terraformAllocationNeeded(income));
		if (SwingUtilities.isMiddleMouseButton(e))
			return cleaned;
		return 0;
	}
	@Override public int govAllocationNeeded(boolean prioritized, GovWorksheet gws)	{
		int cleaned = cleanupAllocationNeeded();
		if (prioritized || gws.promoteWorkers || colony.govUrgeBuildUp())
			return max(cleaned, targetAllocationNeeded(gws.targetPopPercent, gws.totalIncome));
		// cost to terraform planet
		float needed = terraformSpendingNeeded();
		float popToBuy = getNewPopPurchasableLongTerm(gws.targetPopPctToBuy);
		if (popToBuy>0)
			needed += popToBuy * colony().popPurchaseCost();
		float pctNeeded = min(1, needed / gws.totalIncome);
		int ticks = ceil(pctNeeded * MAX_TICKS);
		return max(cleaned, ticks);
	}
}
