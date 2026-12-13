(function(){
const seed=[
{id:"MED001",name:"Paracetamol",strength:"500 mg · Tablet",category:"Analgesic",batch:"PCM24081",expiry:"2027-08-31",stock:240,price:2.5},
{id:"MED002",name:"Amoxicillin",strength:"500 mg · Capsule",category:"Antibiotic",batch:"AMX24032",expiry:"2027-05-31",stock:96,price:8},
{id:"MED003",name:"Cetirizine",strength:"10 mg · Tablet",category:"Antihistamine",batch:"CTZ24116",expiry:"2027-11-30",stock:180,price:3},
{id:"MED004",name:"Omeprazole",strength:"20 mg · Capsule",category:"Antacid",batch:"OMP24019",expiry:"2027-06-30",stock:125,price:5.5},
{id:"MED005",name:"Metformin",strength:"500 mg · Tablet",category:"Antidiabetic",batch:"MET24077",expiry:"2027-09-30",stock:210,price:4},
{id:"MED006",name:"ORS",strength:"21 g · Sachet",category:"Electrolyte",batch:"ORS24045",expiry:"2027-04-30",stock:75,price:18},
{id:"MED007",name:"Azithromycin",strength:"500 mg · Tablet",category:"Antibiotic",batch:"AZI24066",expiry:"2027-03-31",stock:64,price:14},
{id:"MED008",name:"Vitamin D3",strength:"60,000 IU · Capsule",category:"Supplement",batch:"VTD24091",expiry:"2027-12-31",stock:110,price:12}
];
let inventory=JSON.parse(localStorage.getItem("medaxis_demo_pharmacy_inventory")||"null")||seed.map(x=>({...x}));
let cart=[],selectedPatient=null,lastBill=null;
let history=JSON.parse(localStorage.getItem("medaxis_demo_pharmacy_bills")||"[]");
const money=n=>"₹"+Number(n||0).toFixed(2);
const pdfMoney=n=>"INR "+Number(n||0).toFixed(2);
const byId=id=>document.getElementById(id);
const esc=s=>String(s??"").replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
const patientName=p=>[p.firstName,p.middleName,p.lastName].filter(Boolean).join(" ");
function alertBox(type,msg){const el=byId("pharmacyAlert");el.className="alert "+type;el.textContent=msg;el.style.display="block";}
function renderMedicines(){
 const q=(byId("pharmacyMedicineSearch").value||"").toLowerCase();
 const rows=inventory.filter(m=>[m.name,m.strength,m.category,m.batch].join(" ").toLowerCase().includes(q));
 byId("pharmacyMedicineCount").textContent=rows.length+" medicines";
 byId("pharmacyMedicineRows").innerHTML=rows.map(m=>'<tr><td><strong>'+esc(m.name)+'</strong><br><span class="subtitle">'+esc(m.category)+'</span></td><td>'+esc(m.strength)+'</td><td>'+esc(m.batch)+'</td><td>'+new Date(m.expiry+"T00:00:00").toLocaleDateString()+'</td><td><span class="badge">'+m.stock+' units</span></td><td>'+money(m.price)+'</td><td><input id="pharmQty_'+m.id+'" type="number" min="1" max="'+m.stock+'" value="1" style="width:76px;padding:7px"></td><td><button class="btn btn-outline btn-small" onclick="addPharmacyMedicine(\''+m.id+'\')">Add</button></td></tr>').join("");
}
function addMedicine(id){
 const m=inventory.find(x=>x.id===id),qty=Number(byId("pharmQty_"+id)?.value||0),existing=cart.find(x=>x.id===id),next=(existing?.qty||0)+qty;
 if(!m||!Number.isInteger(qty)||qty<1){alertBox("error","Enter a valid quantity.");return;}
 if(next>m.stock){alertBox("error","Requested quantity exceeds available demo stock.");return;}
 if(existing)existing.qty=next;else cart.push({...m,qty});
 alertBox("success",m.name+" added to cart.");renderCart();
}
function renderCart(){
 byId("pharmacyCartRows").innerHTML=cart.map(m=>'<tr><td><strong>'+esc(m.name)+'</strong><br><span class="subtitle">'+esc(m.strength)+'</span></td><td>'+money(m.price)+'</td><td><input type="number" min="1" max="'+m.stock+'" value="'+m.qty+'" style="width:76px;padding:7px" onchange="updatePharmacyQuantity(\''+m.id+'\',this.value)"></td><td>'+money(m.price*m.qty)+'</td><td><button class="link-btn" onclick="removePharmacyMedicine(\''+m.id+'\')">Remove</button></td></tr>').join("");
 byId("pharmacyCartEmpty").classList.toggle("hidden",cart.length>0);
 const total=cart.reduce((a,m)=>a+m.price*m.qty,0);
 byId("pharmacySubtotal").textContent=money(total);byId("pharmacyGrandTotal").textContent=money(total);
 byId("pharmacyDispenseButton").disabled=!cart.length||!selectedPatient;
}
function searchPatients(){
 const q=(byId("pharmacyPatientSearch").value||"").trim().toLowerCase(),box=byId("pharmacyPatientResults");
 if(!q){box.innerHTML="";return;}
 const matches=(window.apiPatientCache||[]).filter(p=>[patientName(p),p.mrn,p.mobile].join(" ").toLowerCase().includes(q)).slice(0,8);
 box.innerHTML=matches.map(p=>'<button type="button" class="pharmacy-patient-option" onclick="selectPharmacyPatient(\''+String(p.id).replace(/'/g,"\\'")+'\')"><strong>'+esc(patientName(p))+'</strong><br><span class="subtitle">MRN: '+esc(p.mrn)+' · '+esc(p.mobile||"No mobile")+'</span></button>').join("")||'<div class="notice">No matching patients in the loaded patient list. Open Patient Search to refresh the list.</div>';
}
function selectPatient(id){
 selectedPatient=(window.apiPatientCache||[]).find(p=>String(p.id)===String(id))||null;
 if(selectedPatient){byId("pharmacySelectedPatient").innerHTML="<strong>"+esc(patientName(selectedPatient))+"</strong><br>MRN: "+esc(selectedPatient.mrn)+" · "+esc(selectedPatient.mobile||"No mobile");byId("pharmacyPatientResults").innerHTML="";byId("pharmacyPatientSearch").value=patientName(selectedPatient);}
 else byId("pharmacySelectedPatient").textContent="No patient selected";
 renderCart();
}
function updateQty(id,value){
 const item=cart.find(x=>x.id===id),qty=Number(value),stock=inventory.find(x=>x.id===id)?.stock||0;
 if(!item)return;if(!Number.isInteger(qty)||qty<1||qty>stock){alertBox("error","Quantity must be between 1 and "+stock+".");renderCart();return;}item.qty=qty;renderCart();
}
function removeMedicine(id){cart=cart.filter(x=>x.id!==id);renderCart();}
function clearCart(){cart=[];renderCart();}
function showBill(b){
 byId("pharmacyBillPanel").classList.remove("hidden");byId("pharmacyBillMeta").textContent=b.id+" · "+new Date(b.date).toLocaleString();
 byId("pharmacyBill").innerHTML='<div class="pharmacy-bill-head"><div><h2 style="margin:0;color:#176b87">MedAxis</h2><div class="subtitle">Hospital Information Management System</div><strong>PHARMACY BILL</strong></div><div style="text-align:right;font-size:12px"><strong>'+esc(b.id)+'</strong><br>'+new Date(b.date).toLocaleString()+'</div></div><p><strong>Patient:</strong> '+esc(b.patient.name)+'<br><strong>MRN:</strong> '+esc(b.patient.mrn)+'<br><strong>Mobile:</strong> '+esc(b.patient.mobile||"—")+'</p><div class="table-wrap"><table><thead><tr><th>Medicine</th><th>Batch</th><th>Qty</th><th>Rate</th><th>Amount</th></tr></thead><tbody>'+b.items.map(m=>'<tr><td>'+esc(m.name)+'<br><span class="subtitle">'+esc(m.strength)+'</span></td><td>'+esc(m.batch)+'</td><td>'+m.qty+'</td><td>'+money(m.price)+'</td><td>'+money(m.amount)+'</td></tr>').join("")+'</tbody></table></div><div style="text-align:right;margin-top:16px;font-size:18px"><strong>Total: '+money(b.total)+'</strong></div><p class="notice">Dispensing transaction saved in MedAxis. Tax amount: '+money(b.taxAmount||0)+'</p>';
}
async function dispense(){
 if(!selectedPatient){alertBox("error","Select a patient before dispensing.");return;}
 if(!cart.length){alertBox("error","Add at least one medicine.");return;}
 const button=byId("pharmacyDispenseButton");
 if(button){button.disabled=true;button.textContent="Processing...";}
 try{
  const result=await window.apiRequest("/pharmacy/medications/dispenses",{
   method:"POST",
   body:JSON.stringify({
    patientId:selectedPatient.id,
    items:cart.map(item=>({medicineId:item.id,quantity:item.qty}))
   })
  });
  const bill={
   id:result.invoiceNumber,
   date:result.dispensedAt,
   patient:result.patient,
   items:(result.items||[]).map(item=>({
    name:item.name,strength:item.strength,batch:item.batch,
    qty:Number(item.qty),price:Number(item.price),amount:Number(item.amount)
   })),
   subtotal:Number(result.subtotal||0),
   taxAmount:Number(result.taxAmount||0),
   total:Number(result.totalAmount||0)
  };
  lastBill=bill;
  cart=[];
  await loadMedicationMaster();
  renderCart();
  renderHistory();
  showBill(bill);
  alertBox("success","Dispensing completed. Stock has been updated and invoice "+bill.id+" saved.");
  if(window.medaxisAuditLog)window.medaxisAuditLog("ACTION","Pharmacy","Dispensed medicines under invoice "+bill.id);
 }catch(error){
  alertBox("error",error.message||"Unable to complete dispensing.");
 }finally{
  if(button){button.disabled=!cart.length||!selectedPatient;button.textContent="Dispense & Generate Bill";}
 }
}
async function renderHistory(){
 const rows=byId("pharmacyHistoryRows");if(!rows)return;
 try{
  const records=await window.apiRequest("/pharmacy/medications/dispenses?limit=20");
  rows.innerHTML=(records||[]).map(b=>'<tr><td><strong>'+esc(b.id)+'</strong></td><td>'+new Date(b.date).toLocaleString()+'</td><td>'+esc(b.patient)+'</td><td>'+esc(b.mrn)+'</td><td>'+Number(b.items)+'</td><td>'+money(b.total)+'</td></tr>').join("");
  byId("pharmacyHistoryEmpty").classList.toggle("hidden",(records||[]).length>0);
  if(!(records||[]).length)byId("pharmacyHistoryEmpty").textContent="No dispensing transactions found.";
 }catch(error){
  rows.innerHTML='<tr><td colspan="6" class="empty">Unable to load dispensing history: '+esc(error.message)+'</td></tr>';
  byId("pharmacyHistoryEmpty").classList.add("hidden");
 }
}
function downloadBill(){
 if(!lastBill)return;
 if(!window.jspdf?.jsPDF){printBill();return;}
 const {jsPDF}=window.jspdf,doc=new jsPDF(),b=lastBill;
 doc.setFontSize(20);doc.setTextColor(23,107,135);doc.text("MedAxis",14,18);doc.setTextColor(29,41,53);doc.setFontSize(13);doc.text("PHARMACY BILL",14,28);
 doc.setFontSize(10);doc.text("Bill No: "+b.id,14,38);doc.text("Date: "+new Date(b.date).toLocaleString(),14,44);doc.text("Patient: "+b.patient.name,14,52);doc.text("MRN: "+b.patient.mrn,14,58);
 let y=72;doc.setFont("helvetica","bold");doc.text("Medicine",14,y);doc.text("Batch",85,y);doc.text("Qty",125,y);doc.text("Rate",145,y);doc.text("Amount",175,y,{align:"right"});y+=7;doc.setFont("helvetica","normal");
 b.items.forEach(m=>{if(y>270){doc.addPage();y=20;}doc.text(m.name.slice(0,32),14,y);doc.text(m.batch,85,y);doc.text(String(m.qty),125,y);doc.text(pdfMoney(m.price),145,y);doc.text(pdfMoney(m.amount),175,y,{align:"right"});y+=8;});
 y+=8;doc.setFont("helvetica","bold");doc.text("Total: "+pdfMoney(b.total),175,y,{align:"right"});doc.setFont("helvetica","normal");doc.setFontSize(8);doc.text("MedAxis pharmacy dispensing transaction.",14,285);doc.save(b.id+".pdf");
}
function printBill(){
 if(!lastBill)return;const w=window.open("","_blank","width=850,height=700");if(!w){alertBox("error","Please allow pop-ups to print the bill.");return;}
 w.document.write('<html><head><title>MedAxis Pharmacy Bill</title><style>body{font-family:Arial;padding:24px;color:#1d2935}table{width:100%;border-collapse:collapse}th,td{text-align:left;padding:9px;border-bottom:1px solid #ddd;font-size:12px}.pharmacy-bill-head{display:flex;justify-content:space-between;border-bottom:2px solid #176b87;padding-bottom:12px}.subtitle,.notice{color:#647484;font-size:11px}</style></head><body>'+byId("pharmacyBill").innerHTML+'</body></html>');w.document.close();w.focus();w.print();
}

let masterLoaded=false;
let masterRows=[];
function masterMessage(type,message){const el=byId("pharmacyMasterAlert");el.className="alert "+type;el.textContent=message;el.style.display="block";}
function mapMasterMedicine(row){return {id:String(row.id),name:row.medicine,strength:row.strengthForm||"",category:"Medication",batch:row.batch,expiry:String(row.expiry).slice(0,10),stock:Number(row.available),price:Number(row.unitPrice)};}
async function loadMedicationMaster(){
 const body=byId("pharmacyMasterRows");
 try{
  const rows=await window.apiRequest("/pharmacy/medications");
  masterRows=rows||[];
  const count=byId("pharmacyMasterCount");
  if(count)count.textContent=masterRows.length+" medicines";
  if(body)body.innerHTML=masterRows.map(m=>'<tr><td><strong>'+esc(m.medicine)+'</strong></td><td>'+esc(m.strengthForm||"")+'</td><td>'+esc(m.batch)+'</td><td>'+new Date(String(m.expiry).slice(0,10)+"T00:00:00").toLocaleDateString()+'</td><td><span class="badge">'+Number(m.available)+' units</span></td><td>'+money(m.unitPrice)+'</td></tr>').join("")||'<tr><td colspan="6" class="empty">No medicines added yet.</td></tr>';
  inventory=masterRows.map(mapMasterMedicine);
  renderMedicines();
  masterLoaded=true;
 }catch(error){
  if(body)body.innerHTML='<tr><td colspan="6" class="empty">Unable to load medication master: '+esc(error.message)+'</td></tr>';
  else console.error("Unable to load medication master:",error);
 }
}
async function saveMasterMedicine(event){
 event.preventDefault();
 const button=byId("pharmacyMasterSave");
 const payload={medicine:byId("masterMedicine").value.trim(),strengthForm:byId("masterStrengthForm").value.trim(),batch:byId("masterBatch").value.trim(),expiry:byId("masterExpiry").value,available:Number(byId("masterAvailable").value),unitPrice:Number(byId("masterUnitPrice").value)};
 if(!payload.medicine||!payload.strengthForm||!payload.batch||!payload.expiry||!Number.isFinite(payload.available)||payload.available<=0||!Number.isFinite(payload.unitPrice)||payload.unitPrice<0){masterMessage("error","Enter valid values in all medication fields.");return;}
 button.disabled=true;button.textContent="Saving...";
 try{
  await window.apiRequest("/pharmacy/medications",{method:"POST",body:JSON.stringify(payload)});
  byId("pharmacyMedicationForm").reset();
  masterMessage("success","Medicine and opening batch stock saved successfully.");
  await loadMedicationMaster();
 }catch(error){masterMessage("error",error.message||"Unable to save medicine.");}
 finally{button.disabled=false;button.textContent="Add Medicine";}
}

window.renderPharmacyMedicines=()=>{renderMedicines();if(!masterLoaded)loadMedicationMaster();};window.addPharmacyMedicine=addMedicine;window.renderPharmacyCart=renderCart;window.updatePharmacyQuantity=updateQty;window.removePharmacyMedicine=removeMedicine;window.clearPharmacyCart=clearCart;window.selectPharmacyPatient=selectPatient;window.dispensePharmacyCart=dispense;window.renderPharmacyHistory=renderHistory;window.downloadPharmacyBill=downloadBill;window.printPharmacyBill=printBill;
document.addEventListener("DOMContentLoaded",()=>{byId("pharmacyPatientSearch").addEventListener("input",searchPatients);byId("pharmacyMedicationForm")?.addEventListener("submit",saveMasterMedicine);});
})();